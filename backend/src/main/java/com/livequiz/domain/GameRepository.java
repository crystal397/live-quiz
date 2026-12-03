package com.livequiz.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GameRepository extends JpaRepository<Game, Long> {
    Optional<Game> findByCode(String code);

    boolean existsByCode(String code);

    List<Game> findByQuizIdOrderByCreatedAtDesc(Long quizId);

    boolean existsByQuizIdAndPhaseIn(Long quizId, Collection<Phase> phases);

    List<Game> findByPhaseAndClosesAtBefore(Phase phase, Instant now);
}
