package com.livequiz.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "answer")
public class Answer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "game_id", nullable = false)
    private Long gameId;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "player_id", nullable = false)
    private Long playerId;

    @Column(name = "option_index", nullable = false)
    private int optionIndex;

    @Column(nullable = false)
    private boolean correct;

    @Column(nullable = false)
    private int points;

    /** 보기가 열린 뒤 서버가 답을 받기까지 걸린 시간. */
    @Column(name = "elapsed_ms", nullable = false)
    private int elapsedMs;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Answer() {
    }

    public Answer(Long gameId, Long questionId, Long playerId, int optionIndex, boolean correct, int points,
                  int elapsedMs, Instant createdAt) {
        this.gameId = gameId;
        this.questionId = questionId;
        this.playerId = playerId;
        this.optionIndex = optionIndex;
        this.correct = correct;
        this.points = points;
        this.elapsedMs = elapsedMs;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getGameId() { return gameId; }
    public Long getQuestionId() { return questionId; }
    public Long getPlayerId() { return playerId; }
    public int getOptionIndex() { return optionIndex; }
    public boolean isCorrect() { return correct; }
    public int getPoints() { return points; }
    public int getElapsedMs() { return elapsedMs; }
    public Instant getCreatedAt() { return createdAt; }
}
