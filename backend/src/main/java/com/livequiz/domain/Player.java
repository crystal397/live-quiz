package com.livequiz.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "player")
public class Player {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "game_id", nullable = false)
    private Long gameId;

    /** 휴대폰만 아는 비밀 값. 답을 낼 때 본인 확인에 쓴다. */
    @Column(name = "player_key", nullable = false, unique = true, length = 64)
    private String playerKey;

    @Column(nullable = false, length = 20)
    private String nickname;

    /** 중복 검사용 (공백 제거 + 소문자). */
    @Column(name = "nickname_key", nullable = false, length = 20)
    private String nicknameKey;

    @Column(nullable = false)
    private int score;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    protected Player() {
    }

    public Player(Long gameId, String playerKey, String nickname, String nicknameKey) {
        this.gameId = gameId;
        this.playerKey = playerKey;
        this.nickname = nickname;
        this.nicknameKey = nicknameKey;
        this.joinedAt = Instant.now();
    }

    public void addScore(int points) {
        this.score += points;
    }

    public Long getId() { return id; }
    public Long getGameId() { return gameId; }
    public String getPlayerKey() { return playerKey; }
    public String getNickname() { return nickname; }
    public int getScore() { return score; }
    public Instant getJoinedAt() { return joinedAt; }
}
