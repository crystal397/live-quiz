package com.livequiz.service;

import com.livequiz.config.AppProperties;
import com.livequiz.domain.Answer;
import com.livequiz.domain.AnswerRepository;
import com.livequiz.domain.Game;
import com.livequiz.domain.GameRepository;
import com.livequiz.domain.Phase;
import com.livequiz.domain.Player;
import com.livequiz.domain.PlayerRepository;
import com.livequiz.domain.Quiz;
import com.livequiz.domain.QuizQuestion;
import com.livequiz.domain.QuizQuestionRepository;
import com.livequiz.domain.QuizRepository;
import com.livequiz.service.Scoring.Ranked;
import com.livequiz.service.Scoring.Standing;
import com.livequiz.web.ApiException;
import com.livequiz.web.Dto.AdminGame;
import com.livequiz.web.Dto.AnswerRequest;
import com.livequiz.web.Dto.GameSummary;
import com.livequiz.web.Dto.JoinRequest;
import com.livequiz.web.Dto.JoinResponse;
import com.livequiz.web.Dto.Me;
import com.livequiz.web.Dto.Music;
import com.livequiz.web.Dto.MyAnswer;
import com.livequiz.web.Dto.PlayQuestion;
import com.livequiz.web.Dto.PlayerRow;
import com.livequiz.web.Dto.PlayerState;
import com.livequiz.web.Dto.RankRow;
import com.livequiz.web.Dto.ScreenState;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 게임 진행의 중심.
 *
 * <p>상태를 바꾸는 일(단계 이동, 답 제출, 내보내기)은 게임마다 잠금(lock)을 잡고 하나씩 처리한다.
 * 그래서 85명이 동시에 답을 내도 "모두 답했으면 바로 정답 공개" 같은 판단이 꼬이지 않는다.
 * 잠금 안에서 트랜잭션을 열고 닫아야 하므로 @Transactional 대신 TransactionTemplate 을 쓴다.
 */
@Service
public class GameService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern CODE = Pattern.compile("\\d{6}");
    private static final int MAX_PLAYERS = 300;
    private static final int MAX_NICKNAME = 12;
    /** 제한시간이 끝난 직후 도착한 답(네트워크 지연)도 받아 준다. */
    private static final long ANSWER_GRACE_MS = 500;

    private final GameRepository games;
    private final PlayerRepository players;
    private final AnswerRepository answers;
    private final QuizRepository quizzes;
    private final QuizQuestionRepository questions;
    private final LiveRegistry live;
    private final TransactionTemplate tx;
    private final TransactionTemplate readTx;
    private final long readyMs;

    public GameService(GameRepository games, PlayerRepository players, AnswerRepository answers,
                       QuizRepository quizzes, QuizQuestionRepository questions, LiveRegistry live,
                       PlatformTransactionManager txManager, AppProperties props) {
        this.games = games;
        this.players = players;
        this.answers = answers;
        this.quizzes = quizzes;
        this.questions = questions;
        this.live = live;
        this.tx = new TransactionTemplate(txManager);
        this.readTx = new TransactionTemplate(txManager);
        this.readTx.setReadOnly(true);
        this.readyMs = props.readyMs();
    }

    // ================================================================ 관리자

    public GameSummary create(long quizId) {
        return tx.execute(s -> {
            quizzes.findById(quizId).orElseThrow(() -> ApiException.notFound("퀴즈"));
            if (questions.countByQuizId(quizId) == 0) {
                throw ApiException.badRequest("문제를 하나 이상 만든 뒤 게임을 시작해 주세요.");
            }
            Game g = games.save(new Game(quizId, newCode()));
            return new GameSummary(g.getId(), g.getCode(), g.getPhase(), 0, g.getCreatedAt());
        });
    }

    public AdminGame adminGame(long gameId) {
        return readTx.execute(s -> {
            Game g = game(gameId);
            List<Ranked> ranked = Scoring.rank(standings(g, false));
            List<PlayerRow> rows = new ArrayList<>();
            Map<Long, Instant> joined = new HashMap<>();
            players.findByGameIdOrderByJoinedAtAsc(gameId).forEach(p -> joined.put(p.getId(), p.getJoinedAt()));
            for (Ranked r : ranked) {
                rows.add(new PlayerRow(r.standing().playerId(), r.standing().nickname(), r.standing().score(), r.rank(),
                        joined.get(r.standing().playerId())));
            }
            return new AdminGame(buildScreen(g), rows);
        });
    }

    /** 진행자의 "다음". 단계에 따라 문제 열기 / 정답 공개 / 순위 / 다음 문제 / 시상대. */
    public void next(long gameId) {
        locked(gameId, () -> {
            Game g = game(gameId);
            List<QuizQuestion> qs = questions.findByQuizIdOrderBySortOrderAsc(g.getQuizId());
            Instant now = Instant.now();
            switch (g.getPhase()) {
                case LOBBY -> openQuestion(g, qs, 0, now);
                case QUESTION -> closeQuestion(g, now);
                case REVEAL -> g.setPhase(g.getQuestionIndex() >= qs.size() - 1 ? Phase.FINISHED : Phase.LEADERBOARD);
                case LEADERBOARD -> openQuestion(g, qs, g.getQuestionIndex() + 1, now);
                case FINISHED -> throw ApiException.badRequest("이미 끝난 게임이에요.");
            }
            live.bump(gameId);
            return null;
        });
    }

    /** 남은 문제를 건너뛰고 바로 시상대로. */
    public void finish(long gameId) {
        locked(gameId, () -> {
            Game g = game(gameId);
            if (g.getPhase() == Phase.QUESTION) {
                closeQuestion(g, Instant.now());
            }
            g.setPhase(Phase.FINISHED);
            live.bump(gameId);
            return null;
        });
    }

    /** 부적절한 닉네임 내보내기. 그 사람의 답과 점수도 함께 지운다. */
    public void kick(long playerId) {
        Player p = readTx.execute(s -> players.findById(playerId).orElseThrow(() -> ApiException.notFound("참가자")));
        locked(p.getGameId(), () -> {
            players.deleteById(playerId);
            live.bump(p.getGameId());
            return null;
        });
    }

    public void delete(long gameId) {
        Game g = readTx.execute(s -> game(gameId));
        locked(gameId, () -> {
            games.deleteById(gameId);
            return null;
        });
        live.forget(g.getCode(), gameId);
    }

    /** 제한시간이 지난 문제를 정답 공개로 넘긴다. GameClock 이 0.2초마다 부른다. */
    public void closeExpired() {
        Instant now = Instant.now();
        List<Long> expired = readTx.execute(s ->
                games.findByPhaseAndClosesAtBefore(Phase.QUESTION, now).stream().map(Game::getId).toList());
        for (Long gameId : expired) {
            locked(gameId, () -> {
                Game g = game(gameId);
                if (g.getPhase() == Phase.QUESTION && !g.getClosesAt().isAfter(now)) {
                    closeQuestion(g, now);
                    live.bump(gameId);
                }
                return null;
            });
        }
    }

    // ================================================================ 참가자

    /** 참가 코드 → 게임 id. 폴링마다 DB 를 읽지 않도록 메모리에 기억해 둔다. */
    public long gameIdForCode(String code) {
        if (code == null || !CODE.matcher(code).matches()) {
            throw ApiException.notFound("게임");
        }
        return live.cachedGameId(code).orElseGet(() -> {
            long id = readTx.execute(s -> games.findByCode(code).orElseThrow(() -> ApiException.notFound("게임")).getId());
            live.cacheGameId(code, id);
            return id;
        });
    }

    public JoinResponse join(long gameId, JoinRequest req) {
        return locked(gameId, () -> {
            Game g = game(gameId);
            // 이미 입장한 휴대폰이 새로고침한 경우: 같은 사람으로 이어서
            if (req.playerKey() != null) {
                Optional<Player> existing = players.findByPlayerKey(req.playerKey());
                if (existing.isPresent() && existing.get().getGameId().equals(gameId)) {
                    return new JoinResponse(existing.get().getPlayerKey(), existing.get().getNickname());
                }
            }
            if (g.getPhase() == Phase.FINISHED) {
                throw new ApiException(HttpStatus.CONFLICT, "이미 끝난 게임이에요.");
            }
            String nickname = req.nickname().strip().replaceAll("\\s+", " ");
            if (nickname.isEmpty() || nickname.codePointCount(0, nickname.length()) > MAX_NICKNAME) {
                throw ApiException.badRequest("닉네임은 1~" + MAX_NICKNAME + "자로 정해 주세요.");
            }
            if (nickname.codePoints().anyMatch(Character::isISOControl)) {
                throw ApiException.badRequest("닉네임에 쓸 수 없는 글자가 있어요.");
            }
            String key = nickname.replace(" ", "").toLowerCase(Locale.ROOT);
            if (players.existsByGameIdAndNicknameKey(gameId, key)) {
                throw new ApiException(HttpStatus.CONFLICT, "이미 누가 쓰고 있는 닉네임이에요.");
            }
            if (players.countByGameId(gameId) >= MAX_PLAYERS) {
                throw new ApiException(HttpStatus.CONFLICT, "참가 인원이 가득 찼어요.");
            }
            byte[] secret = new byte[16];
            RANDOM.nextBytes(secret);
            Player p = players.save(new Player(gameId, HexFormat.of().formatHex(secret), nickname, key));
            return new JoinResponse(p.getPlayerKey(), p.getNickname());
        });
    }

    /**
     * 답 제출. receivedAt 은 요청이 서버에 도착한 시각으로, 잠금을 기다린 시간은 점수에 들어가지 않는다.
     */
    public MyAnswer answer(long gameId, AnswerRequest req, Instant receivedAt) {
        return locked(gameId, () -> {
            Game g = game(gameId);
            if (g.getPhase() != Phase.QUESTION || g.getQuestionIndex() != req.questionIndex()) {
                throw new ApiException(HttpStatus.CONFLICT, "이미 지나간 문제예요.");
            }
            if (receivedAt.isBefore(g.getOpensAt())) {
                throw new ApiException(HttpStatus.CONFLICT, "아직 시작 전이에요.");
            }
            if (receivedAt.isAfter(g.getClosesAt().plusMillis(ANSWER_GRACE_MS))) {
                throw new ApiException(HttpStatus.CONFLICT, "시간이 끝났어요.");
            }
            Player p = players.findByPlayerKey(req.playerKey())
                    .filter(x -> x.getGameId().equals(gameId))
                    .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "다시 입장해 주세요."));
            QuizQuestion q = currentQuestion(g).orElseThrow(() -> ApiException.notFound("문제"));
            if (req.optionIndex() < 0 || req.optionIndex() >= q.getOptions().size()) {
                throw ApiException.badRequest("없는 보기예요.");
            }
            if (answers.existsByPlayerIdAndQuestionId(p.getId(), q.getId())) {
                throw new ApiException(HttpStatus.CONFLICT, "이미 답했어요.");
            }
            long elapsed = Math.min(Math.max(0, receivedAt.toEpochMilli() - g.getOpensAt().toEpochMilli()),
                    q.getTimeLimit() * 1000L);
            boolean correct = q.isCorrect(req.optionIndex());
            int points = Scoring.points(correct, elapsed, q.getTimeLimit());
            answers.save(new Answer(gameId, q.getId(), p.getId(), req.optionIndex(), correct, points, (int) elapsed, receivedAt));
            p.addScore(points);
            answers.flush();
            // 모두 답했으면 남은 시간을 기다리지 않고 바로 정답 공개
            if (answers.countByGameIdAndQuestionId(gameId, q.getId()) >= players.countByGameId(gameId)) {
                closeQuestion(g, Instant.now());
                live.bump(gameId);
            }
            return new MyAnswer(req.optionIndex(), null, null);
        });
    }

    public PlayerState playerState(long gameId, String playerKey, long version) {
        return readTx.execute(s -> {
            Game g = game(gameId);
            Quiz quiz = quizzes.findById(g.getQuizId()).orElseThrow(() -> ApiException.notFound("퀴즈"));
            int count = questions.countByQuizId(g.getQuizId());
            Optional<QuizQuestion> q = showsQuestion(g.getPhase()) ? currentQuestion(g) : Optional.empty();
            Player player = playerKey == null ? null
                    : players.findByPlayerKey(playerKey).filter(p -> p.getGameId().equals(gameId)).orElse(null);
            boolean revealed = g.getPhase() == Phase.REVEAL || g.getPhase() == Phase.LEADERBOARD;

            Me me = null;
            MyAnswer myAnswer = null;
            if (player != null) {
                List<Ranked> ranked = Scoring.rank(standings(g, true));
                Ranked mine = ranked.stream().filter(r -> r.standing().playerId() == player.getId()).findFirst().orElseThrow();
                me = new Me(player.getNickname(), mine.standing().score(), mine.rank(), ranked.size());
                if (q.isPresent()) {
                    myAnswer = answers.findByPlayerIdAndQuestionId(player.getId(), q.get().getId())
                            .map(a -> new MyAnswer(a.getOptionIndex(), revealed ? a.isCorrect() : null, revealed ? a.getPoints() : null))
                            .orElse(null);
                }
            }
            return new PlayerState(version, System.currentTimeMillis(), g.getPhase(), quiz.getTitle(),
                    FileStorage.url(quiz.getBackgroundImage()), g.getQuestionIndex(), count,
                    q.map(PlayQuestion::of).orElse(null), epoch(g.getOpensAt()), epoch(g.getClosesAt()),
                    me, myAnswer, g.getPhase() == Phase.REVEAL ? q.map(QuizQuestion::correctIndexes).orElse(null) : null);
        });
    }

    public ScreenState screen(long gameId) {
        return readTx.execute(s -> buildScreen(game(gameId)));
    }

    // ================================================================ CSV

    /** 엑셀에서 바로 열리는 결과표: 순위, 닉네임, 총점, 정답 수, 문제별 O/X(점수). */
    public String exportCsv(long gameId) {
        return readTx.execute(s -> {
            Game g = game(gameId);
            List<QuizQuestion> qs = questions.findByQuizIdOrderBySortOrderAsc(g.getQuizId());
            Map<Long, Map<Long, Answer>> byPlayer = new HashMap<>();
            for (Answer a : answers.findByGameIdOrderByCreatedAtAsc(gameId)) {
                byPlayer.computeIfAbsent(a.getPlayerId(), k -> new HashMap<>()).put(a.getQuestionId(), a);
            }
            StringBuilder sb = new StringBuilder("﻿순위,닉네임,총점,정답 수");
            for (int i = 0; i < qs.size(); i++) {
                sb.append(',').append(i + 1).append("번");
            }
            sb.append("\r\n");
            for (Ranked r : Scoring.rank(standings(g, false))) {
                Map<Long, Answer> mine = byPlayer.getOrDefault(r.standing().playerId(), Map.of());
                long correctCount = mine.values().stream().filter(Answer::isCorrect).count();
                sb.append(r.rank()).append(',').append(csv(r.standing().nickname())).append(',')
                        .append(r.standing().score()).append(',').append(correctCount);
                for (QuizQuestion q : qs) {
                    Answer a = mine.get(q.getId());
                    sb.append(',').append(a == null ? "-" : a.isCorrect() ? "O(" + a.getPoints() + ")" : "X");
                }
                sb.append("\r\n");
            }
            return sb.toString();
        });
    }

    static String csv(String value) {
        String v = !value.isEmpty() && "=+-@".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }

    // ================================================================ 내부

    private ScreenState buildScreen(Game g) {
        Quiz quiz = quizzes.findById(g.getQuizId()).orElseThrow(() -> ApiException.notFound("퀴즈"));
        int count = questions.countByQuizId(g.getQuizId());
        Phase phase = g.getPhase();
        Optional<QuizQuestion> q = showsQuestion(phase) ? currentQuestion(g) : Optional.empty();
        List<Player> all = players.findByGameIdOrderByJoinedAtAsc(g.getId());

        List<String> nicknames = phase == Phase.LOBBY
                ? all.stream().map(Player::getNickname).skip(Math.max(0, all.size() - 80)).toList()
                : null;
        int answered = 0;
        List<Integer> counts = null;
        List<Integer> correct = null;
        if (q.isPresent() && (phase == Phase.QUESTION || phase == Phase.REVEAL)) {
            List<Answer> as = answers.findByGameIdAndQuestionId(g.getId(), q.get().getId());
            answered = as.size();
            if (phase == Phase.REVEAL) {
                int[] c = new int[q.get().getOptions().size()];
                as.forEach(a -> c[a.getOptionIndex()]++);
                counts = Arrays.stream(c).boxed().toList();
                correct = q.get().correctIndexes();
            }
        }
        List<RankRow> leaderboard = null;
        if (phase == Phase.LEADERBOARD || phase == Phase.FINISHED) {
            leaderboard = Scoring.rank(standings(g, false)).stream()
                    .limit(phase == Phase.FINISHED ? 10 : 5)
                    .map(r -> new RankRow(r.rank(), r.standing().nickname(), r.standing().score()))
                    .toList();
        }
        return new ScreenState(g.getId(), live.version(g.getId()), System.currentTimeMillis(), g.getCode(), phase,
                quiz.getTitle(), FileStorage.url(quiz.getBackgroundImage()), g.getQuestionIndex(), count,
                q.map(PlayQuestion::of).orElse(null), epoch(g.getOpensAt()), epoch(g.getClosesAt()),
                all.size(), nicknames, answered, counts, correct, leaderboard, Music.of(quiz));
    }

    /**
     * 순위 계산용 점수표. hideCurrent 가 true 이고 문제가 진행 중이면 이번 문제 점수를 빼고 계산한다
     * (정답 공개 전에 휴대폰 점수가 올라가 정답이 들키지 않도록).
     */
    private List<Standing> standings(Game g, boolean hideCurrent) {
        Map<Long, Integer> pending = new HashMap<>();
        if (hideCurrent && g.getPhase() == Phase.QUESTION) {
            currentQuestion(g).ifPresent(q -> answers.findByGameIdAndQuestionId(g.getId(), q.getId())
                    .forEach(a -> pending.put(a.getPlayerId(), a.getPoints())));
        }
        return players.findByGameIdOrderByJoinedAtAsc(g.getId()).stream()
                .map(p -> new Standing(p.getId(), p.getNickname(), p.getScore() - pending.getOrDefault(p.getId(), 0), p.getJoinedAt()))
                .toList();
    }

    private void openQuestion(Game g, List<QuizQuestion> qs, int index, Instant now) {
        if (index >= qs.size()) {
            g.setPhase(Phase.FINISHED);
            return;
        }
        Instant opens = now.plusMillis(readyMs);
        g.setPhase(Phase.QUESTION);
        g.setQuestionIndex(index);
        g.setOpensAt(opens);
        g.setClosesAt(opens.plusSeconds(qs.get(index).getTimeLimit()));
    }

    private static void closeQuestion(Game g, Instant now) {
        g.setPhase(Phase.REVEAL);
        if (g.getClosesAt() != null && now.isBefore(g.getClosesAt())) {
            g.setClosesAt(now);
        }
    }

    private Optional<QuizQuestion> currentQuestion(Game g) {
        List<QuizQuestion> qs = questions.findByQuizIdOrderBySortOrderAsc(g.getQuizId());
        int i = g.getQuestionIndex();
        return i >= 0 && i < qs.size() ? Optional.of(qs.get(i)) : Optional.empty();
    }

    private static boolean showsQuestion(Phase phase) {
        return phase == Phase.QUESTION || phase == Phase.REVEAL || phase == Phase.LEADERBOARD;
    }

    private Game game(long gameId) {
        return games.findById(gameId).orElseThrow(() -> ApiException.notFound("게임"));
    }

    private <T> T locked(long gameId, Supplier<T> work) {
        synchronized (live.lock(gameId)) {
            return tx.execute(s -> work.get());
        }
    }

    private static Long epoch(Instant t) {
        return t == null ? null : t.toEpochMilli();
    }

    private String newCode() {
        for (int i = 0; i < 50; i++) {
            String code = String.format("%06d", RANDOM.nextInt(1_000_000));
            if (!games.existsByCode(code)) {
                return code;
            }
        }
        throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "참가 코드를 만들지 못했어요. 다시 시도해 주세요.");
    }
}
