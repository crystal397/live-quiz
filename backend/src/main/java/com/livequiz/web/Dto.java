package com.livequiz.web;

import com.livequiz.domain.MusicScene;
import com.livequiz.domain.Phase;
import com.livequiz.domain.Quiz;
import com.livequiz.domain.QuestionType;
import com.livequiz.domain.QuizQuestion;
import com.livequiz.service.FileStorage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** API 로 주고받는 JSON 모양. record 는 필드 이름이 그대로 JSON 키가 된다. 시각은 epoch 밀리초(Long). */
public final class Dto {

    private Dto() {
    }

    /** 장면별로 올린 음악 파일 주소. null 이면 큰 화면이 기본 곡을 튼다. */
    public record Music(String lobby, String question, String podium) {
        public static Music of(Quiz q) {
            return new Music(FileStorage.url(q.getMusic(MusicScene.LOBBY)), FileStorage.url(q.getMusic(MusicScene.QUESTION)),
                    FileStorage.url(q.getMusic(MusicScene.PODIUM)));
        }
    }

    // ---------- 관리자: 퀴즈 편집

    public record OptionView(String label, boolean correct) {
    }

    public record QuestionView(long id, QuestionType type, String title, int timeLimit, List<OptionView> options) {
        public static QuestionView of(QuizQuestion q) {
            return new QuestionView(q.getId(), q.getType(), q.getTitle(), q.getTimeLimit(),
                    q.getOptions().stream().map(o -> new OptionView(o.getLabel(), o.isCorrect())).toList());
        }
    }

    public record QuizSummary(long id, String title, String backgroundUrl, int questionCount, Instant createdAt) {
    }

    public record GameSummary(long id, String code, Phase phase, int playerCount, Instant createdAt) {
    }

    public record QuizDetail(long id, String title, String backgroundUrl, List<QuestionView> questions,
                             List<GameSummary> games, Music music) {
    }

    public record TitleRequest(@NotBlank @Size(max = 200) String title) {
    }

    public record OptionRequest(String label, boolean correct) {
    }

    public record QuestionRequest(@NotNull QuestionType type,
                                  @NotBlank @Size(max = 300) String title,
                                  @NotNull Integer timeLimit,
                                  @NotNull @Size(max = 4) List<@Valid OptionRequest> options) {
    }

    public record OrderRequest(@NotNull List<Long> questionIds) {
    }

    public record LoginRequest(String password) {
    }

    public record LoginResponse(String token) {
    }

    // ---------- 게임 화면 공통

    /** 참가자·큰 화면에 보내는 문제. 정답 정보는 없다. */
    public record PlayQuestion(QuestionType type, String title, List<String> options, int timeLimit) {
        public static PlayQuestion of(QuizQuestion q) {
            return new PlayQuestion(q.getType(), q.getTitle(),
                    q.getOptions().stream().map(o -> o.getLabel()).toList(), q.getTimeLimit());
        }
    }

    public record RankRow(int rank, String nickname, int score) {
    }

    // ---------- 참가자 휴대폰

    public record JoinRequest(@NotBlank @Size(max = 40) String nickname, String playerKey) {
    }

    public record JoinResponse(String playerKey, String nickname) {
    }

    public record AnswerRequest(@NotBlank String playerKey, int questionIndex, int optionIndex) {
    }

    public record Me(String nickname, int score, int rank, int playerCount) {
    }

    /** correct·points 는 정답 공개(REVEAL) 이후에만 채운다. */
    public record MyAnswer(int optionIndex, Boolean correct, Integer points) {
    }

    public record PlayerState(long version, long serverTime, Phase phase, String title, String backgroundUrl,
                              int questionIndex, int questionCount, PlayQuestion question,
                              Long opensAt, Long closesAt,
                              Me me, MyAnswer myAnswer, List<Integer> correctIndexes) {
    }

    // ---------- 큰 화면(프로젝터)

    public record ScreenState(long gameId, long version, long serverTime, String code, Phase phase,
                              String title, String backgroundUrl,
                              int questionIndex, int questionCount, PlayQuestion question,
                              Long opensAt, Long closesAt,
                              int playerCount, List<String> nicknames, int answeredCount,
                              List<Integer> counts, List<Integer> correctIndexes, List<RankRow> leaderboard,
                              Music music) {
    }

    // ---------- 관리자: 게임 진행

    public record PlayerRow(long id, String nickname, int score, int rank, Instant joinedAt) {
    }

    public record AdminGame(ScreenState screen, List<PlayerRow> players) {
    }
}
