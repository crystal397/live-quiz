package com.livequiz.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 0.2초마다 제한시간이 끝난 문제를 찾아 정답 공개로 넘긴다. */
@Component
public class GameClock {

    private static final Logger log = LoggerFactory.getLogger(GameClock.class);
    private final GameService games;

    public GameClock(GameService games) {
        this.games = games;
    }

    @Scheduled(fixedDelay = 200)
    public void tick() {
        try {
            games.closeExpired();
        } catch (RuntimeException e) {
            log.warn("문제 마감 처리 중 오류", e);
        }
    }
}
