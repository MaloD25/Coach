
package com.malo.coach.catalog.player;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PlayerRepository extends JpaRepository<Player, Long> {

    List<Player> findAllByRealClub_League_DivisionLevel(short divisionLevel);

    Optional<Player> findBySourceAndSourcePlayerId(
            String source,
            String sourcePlayerId);
}
