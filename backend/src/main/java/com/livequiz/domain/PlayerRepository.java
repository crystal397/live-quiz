package com.livequiz.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerRepository extends JpaRepository<Player, Long> {
    Optional<Player> findByPlayerKey(String playerKey);

    boolean existsByGameIdAndNicknameKey(Long gameId, String nicknameKey);

    List<Player> findByGameIdOrderByJoinedAtAsc(Long gameId);

    int countByGameId(Long gameId);
}
