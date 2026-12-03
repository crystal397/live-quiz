package com.livequiz.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnswerRepository extends JpaRepository<Answer, Long> {
    List<Answer> findByGameIdAndQuestionId(Long gameId, Long questionId);

    List<Answer> findByGameIdOrderByCreatedAtAsc(Long gameId);

    Optional<Answer> findByPlayerIdAndQuestionId(Long playerId, Long questionId);

    boolean existsByPlayerIdAndQuestionId(Long playerId, Long questionId);

    int countByGameIdAndQuestionId(Long gameId, Long questionId);
}
