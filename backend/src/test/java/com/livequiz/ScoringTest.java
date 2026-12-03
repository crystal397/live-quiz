package com.livequiz;

import static org.assertj.core.api.Assertions.assertThat;

import com.livequiz.service.Scoring;
import com.livequiz.service.Scoring.Ranked;
import com.livequiz.service.Scoring.Standing;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScoringTest {

    @Test
    void 정답은_빠를수록_높은_점수_오답은_0점() {
        assertThat(Scoring.points(true, 0, 20)).isEqualTo(1000);
        assertThat(Scoring.points(true, 10_000, 20)).isEqualTo(750);
        assertThat(Scoring.points(true, 20_000, 20)).isEqualTo(500);
        assertThat(Scoring.points(true, 99_000, 20)).isEqualTo(500); // 시간 초과 직후 도착(유예)도 최소 500
        assertThat(Scoring.points(false, 0, 20)).isZero();
    }

    @Test
    void 같은_점수는_같은_등수() {
        Instant t = Instant.parse("2026-12-24T10:00:00Z");
        List<Ranked> ranked = Scoring.rank(List.of(
                new Standing(1, "가", 900, t),
                new Standing(2, "나", 1800, t.plusSeconds(1)),
                new Standing(3, "다", 900, t.plusSeconds(2)),
                new Standing(4, "라", 0, t.plusSeconds(3))));

        assertThat(ranked).extracting(r -> r.standing().nickname()).containsExactly("나", "가", "다", "라");
        assertThat(ranked).extracting(Ranked::rank).containsExactly(1, 2, 2, 4);
    }
}
