package com.livequiz.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "game")
public class Game {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "quiz_id", nullable = false)
    private Long quizId;

    @Column(nullable = false, unique = true, length = 6)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Phase phase = Phase.LOBBY;

    /** 지금 문제의 순서(0부터). 로비에서는 -1. */
    @Column(name = "question_index", nullable = false)
    private int questionIndex = -1;

    /** 보기 버튼이 열리는 시각 (준비 카운트다운이 끝나는 시각). */
    @Column(name = "opens_at")
    private Instant opensAt;

    /** 제한시간이 끝나는 시각. */
    @Column(name = "closes_at")
    private Instant closesAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Game() {
    }

    public Game(Long quizId, String code) {
        this.quizId = quizId;
        this.code = code;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getQuizId() { return quizId; }
    public String getCode() { return code; }
    public Phase getPhase() { return phase; }
    public void setPhase(Phase phase) { this.phase = phase; }
    public int getQuestionIndex() { return questionIndex; }
    public void setQuestionIndex(int questionIndex) { this.questionIndex = questionIndex; }
    public Instant getOpensAt() { return opensAt; }
    public void setOpensAt(Instant opensAt) { this.opensAt = opensAt; }
    public Instant getClosesAt() { return closesAt; }
    public void setClosesAt(Instant closesAt) { this.closesAt = closesAt; }
    public Instant getCreatedAt() { return createdAt; }
}
