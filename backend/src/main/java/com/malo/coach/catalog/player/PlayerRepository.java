
package com.malo.coach.catalog.player;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

import java.util.List;

public interface PlayerRepository extends JpaRepository<Player, Long> {

    @EntityGraph(attributePaths = "realClub")
    List<Player> findAllByRealClub_League_DivisionLevel(short divisionLevel);

    Optional<Player> findBySourceAndSourcePlayerId(
            String source,
            String sourcePlayerId);
}
