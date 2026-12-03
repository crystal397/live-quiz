package com.livequiz.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 점수 계산과 순위. DB 를 쓰지 않는 순수 함수라 테스트하기 쉽다. */
public final class Scoring {

    static final int MAX_POINTS = 1000;
    static final int MIN_POINTS = 500;

    private Scoring() {
    }

    /**
     * 정답이면 500~1000점. 보기가 열리자마자 맞히면 1000점, 제한시간 끝에 맞히면 500점.
     * 틀리면 0점 (빨리 찍기만 해서는 점수를 못 받도록).
     */
    public static int points(boolean correct, long elapsedMs, int timeLimitSec) {
        if (!correct) {
            return 0;
        }
        long limitMs = timeLimitSec * 1000L;
        double ratio = Math.min(1.0, Math.max(0.0, (double) elapsedMs / limitMs));
        return (int) Math.round(MAX_POINTS - (MAX_POINTS - MIN_POINTS) * ratio);
    }

    /** 순위 계산에 필요한 참가자 정보. */
    public record Standing(long playerId, String nickname, int score, Instant joinedAt) {
    }

    public record Ranked(int rank, Standing standing) {
    }

    /** 점수 높은 순. 같은 점수는 같은 등수(1, 2, 2, 4 …)이고, 그 안에서는 먼저 입장한 순서. */
    public static List<Ranked> rank(List<Standing> standings) {
        List<Standing> sorted = new ArrayList<>(standings);
        sorted.sort(Comparator.comparingInt(Standing::score).reversed()
                .thenComparing(Standing::joinedAt)
                .thenComparingLong(Standing::playerId));
        List<Ranked> result = new ArrayList<>(sorted.size());
        int rank = 0;
        for (int i = 0; i < sorted.size(); i++) {
            if (i == 0 || sorted.get(i).score() != sorted.get(i - 1).score()) {
                rank = i + 1;
            }
            result.add(new Ranked(rank, sorted.get(i)));
        }
        return result;
    }
}
