package com.livequiz.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "quiz")
public class Quiz {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "background_image", length = 100)
    private String backgroundImage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** 장면별로 올린 음악 파일 이름. null 이면 기본 곡. */
    @Column(name = "music_lobby", length = 100)
    private String musicLobby;

    @Column(name = "music_question", length = 100)
    private String musicQuestion;

    @Column(name = "music_podium", length = 100)
    private String musicPodium;

    protected Quiz() {
    }

    public Quiz(String title) {
        this.title = title;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getBackgroundImage() { return backgroundImage; }
    public void setBackgroundImage(String backgroundImage) { this.backgroundImage = backgroundImage; }
    public Instant getCreatedAt() { return createdAt; }

    public String getMusic(MusicScene scene) {
        return switch (scene) {
            case LOBBY -> musicLobby;
            case QUESTION -> musicQuestion;
            case PODIUM -> musicPodium;
        };
    }

    public void setMusic(MusicScene scene, String file) {
        switch (scene) {
            case LOBBY -> musicLobby = file;
            case QUESTION -> musicQuestion = file;
            case PODIUM -> musicPodium = file;
        }
    }
}
