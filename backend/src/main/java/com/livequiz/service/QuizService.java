package com.livequiz.service;

import com.livequiz.domain.GameRepository;
import com.livequiz.domain.MusicScene;
import com.livequiz.domain.Phase;
import com.livequiz.domain.PlayerRepository;
import com.livequiz.domain.QuestionType;
import com.livequiz.domain.Quiz;
import com.livequiz.domain.QuizOption;
import com.livequiz.domain.QuizQuestion;
import com.livequiz.domain.QuizQuestionRepository;
import com.livequiz.domain.QuizRepository;
import com.livequiz.web.ApiException;
import com.livequiz.web.Dto.GameSummary;
import com.livequiz.web.Dto.Music;
import com.livequiz.web.Dto.OptionRequest;
import com.livequiz.web.Dto.QuestionRequest;
import com.livequiz.web.Dto.QuestionView;
import com.livequiz.web.Dto.QuizDetail;
import com.livequiz.web.Dto.QuizSummary;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** 퀴즈와 문제 편집. */
@Service
@Transactional
public class QuizService {

    private static final int MAX_QUESTIONS = 50;
    private static final List<Phase> RUNNING = List.of(Phase.QUESTION, Phase.REVEAL, Phase.LEADERBOARD);

    private final QuizRepository quizzes;
    private final QuizQuestionRepository questions;
    private final GameRepository games;
    private final PlayerRepository players;
    private final FileStorage files;

    public QuizService(QuizRepository quizzes, QuizQuestionRepository questions, GameRepository games,
                       PlayerRepository players, FileStorage files) {
        this.quizzes = quizzes;
        this.questions = questions;
        this.games = games;
        this.players = players;
        this.files = files;
    }

    @Transactional(readOnly = true)
    public List<QuizSummary> list() {
        return quizzes.findAllByOrderByCreatedAtDesc().stream()
                .map(q -> new QuizSummary(q.getId(), q.getTitle(), FileStorage.url(q.getBackgroundImage()),
                        questions.countByQuizId(q.getId()), q.getCreatedAt()))
                .toList();
    }

    public QuizDetail create(String title) {
        return detail(quizzes.save(new Quiz(title.strip())).getId());
    }

    @Transactional(readOnly = true)
    public QuizDetail detail(long quizId) {
        Quiz quiz = quiz(quizId);
        List<QuestionView> qs = questions.findByQuizIdOrderBySortOrderAsc(quizId).stream().map(QuestionView::of).toList();
        List<GameSummary> gs = games.findByQuizIdOrderByCreatedAtDesc(quizId).stream()
                .map(g -> new GameSummary(g.getId(), g.getCode(), g.getPhase(), players.countByGameId(g.getId()), g.getCreatedAt()))
                .toList();
        return new QuizDetail(quiz.getId(), quiz.getTitle(), FileStorage.url(quiz.getBackgroundImage()), qs, gs, Music.of(quiz));
    }

    public QuizDetail rename(long quizId, String title) {
        quiz(quizId).setTitle(title.strip());
        return detail(quizId);
    }

    public void delete(long quizId) {
        Quiz quiz = quiz(quizId);
        String background = quiz.getBackgroundImage();
        List<String> music = java.util.Arrays.stream(MusicScene.values()).map(quiz::getMusic).toList();
        quizzes.delete(quiz); // 문제·게임·참가자·답은 DB 의 ON DELETE CASCADE 로 함께 지워진다
        quizzes.flush();
        files.delete(background);
        music.forEach(files::delete);
    }

    /** 장면별 배경 음악 파일 올리기 (기본 곡 대신 재생). */
    public QuizDetail setMusic(long quizId, MusicScene scene, MultipartFile file) {
        Quiz quiz = quiz(quizId);
        String old = quiz.getMusic(scene);
        quiz.setMusic(scene, files.saveAudio(file));
        files.delete(old);
        return detail(quizId);
    }

    public QuizDetail clearMusic(long quizId, MusicScene scene) {
        Quiz quiz = quiz(quizId);
        files.delete(quiz.getMusic(scene));
        quiz.setMusic(scene, null);
        return detail(quizId);
    }

    public QuizDetail setBackground(long quizId, MultipartFile file) {
        Quiz quiz = quiz(quizId);
        String old = quiz.getBackgroundImage();
        quiz.setBackgroundImage(files.saveImage(file));
        files.delete(old);
        return detail(quizId);
    }

    public QuizDetail clearBackground(long quizId) {
        Quiz quiz = quiz(quizId);
        files.delete(quiz.getBackgroundImage());
        quiz.setBackgroundImage(null);
        return detail(quizId);
    }

    // ---------------------------------------------------------------- 문제

    public QuestionView addQuestion(long quizId, QuestionRequest req) {
        quiz(quizId);
        ensureNotRunning(quizId);
        int count = questions.countByQuizId(quizId);
        if (count >= MAX_QUESTIONS) {
            throw ApiException.badRequest("문제는 " + MAX_QUESTIONS + "개까지 만들 수 있어요.");
        }
        QuizQuestion q = new QuizQuestion(quizId, count);
        apply(q, req);
        return QuestionView.of(questions.save(q));
    }

    public QuestionView updateQuestion(long questionId, QuestionRequest req) {
        QuizQuestion q = question(questionId);
        ensureNotRunning(q.getQuizId());
        apply(q, req);
        return QuestionView.of(q);
    }

    public QuizDetail deleteQuestion(long questionId) {
        QuizQuestion q = question(questionId);
        long quizId = q.getQuizId();
        ensureNotRunning(quizId);
        questions.delete(q);
        questions.flush();
        List<QuizQuestion> rest = questions.findByQuizIdOrderBySortOrderAsc(quizId);
        for (int i = 0; i < rest.size(); i++) {
            rest.get(i).setSortOrder(i);
        }
        return detail(quizId);
    }

    public QuizDetail reorder(long quizId, List<Long> questionIds) {
        ensureNotRunning(quizId);
        List<QuizQuestion> current = questions.findByQuizIdOrderBySortOrderAsc(quizId);
        Map<Long, QuizQuestion> byId = current.stream().collect(Collectors.toMap(QuizQuestion::getId, Function.identity()));
        if (questionIds.size() != current.size() || !byId.keySet().equals(new HashSet<>(questionIds))) {
            throw ApiException.badRequest("문제 목록이 바뀌었어요. 새로고침 후 다시 시도해 주세요.");
        }
        for (int i = 0; i < questionIds.size(); i++) {
            byId.get(questionIds.get(i)).setSortOrder(i);
        }
        return detail(quizId);
    }

    /** 문제 유형에 맞게 값을 검사하고 채운다. */
    static void apply(QuizQuestion q, QuestionRequest req) {
        int timeLimit = req.timeLimit();
        if (timeLimit < 5 || timeLimit > 120) {
            throw ApiException.badRequest("제한시간은 5~120초로 정해 주세요.");
        }
        List<QuizOption> options = new ArrayList<>();
        if (req.type() == QuestionType.TRUE_FALSE) {
            if (req.options().size() != 2) {
                throw ApiException.badRequest("O/X 문제는 보기가 O, X 두 개예요.");
            }
            boolean oCorrect = req.options().get(0).correct();
            if (oCorrect == req.options().get(1).correct()) {
                throw ApiException.badRequest("O 와 X 중 정답을 하나 골라 주세요.");
            }
            options.add(new QuizOption("O", oCorrect));
            options.add(new QuizOption("X", !oCorrect));
        } else {
            for (OptionRequest o : req.options()) {
                String label = o.label() == null ? "" : o.label().strip();
                if (!label.isEmpty()) {
                    if (label.length() > 100) {
                        throw ApiException.badRequest("보기는 100자 이내로 적어 주세요.");
                    }
                    options.add(new QuizOption(label, o.correct()));
                }
            }
            if (options.size() < 2) {
                throw ApiException.badRequest("보기는 2~4개로 만들어 주세요.");
            }
            if (options.stream().noneMatch(QuizOption::isCorrect)) {
                throw ApiException.badRequest("정답 보기를 하나 이상 골라 주세요.");
            }
        }
        q.setType(req.type());
        q.setTitle(req.title().strip());
        q.setTimeLimit(timeLimit);
        q.setOptions(options);
    }

    private void ensureNotRunning(long quizId) {
        if (games.existsByQuizIdAndPhaseIn(quizId, RUNNING)) {
            throw new ApiException(HttpStatus.CONFLICT, "진행 중인 게임이 있어 문제를 바꿀 수 없어요. 게임이 끝난 뒤 수정해 주세요.");
        }
    }

    Quiz quiz(long quizId) {
        return quizzes.findById(quizId).orElseThrow(() -> ApiException.notFound("퀴즈"));
    }

    QuizQuestion question(long questionId) {
        return questions.findById(questionId).orElseThrow(() -> ApiException.notFound("문제"));
    }
}
