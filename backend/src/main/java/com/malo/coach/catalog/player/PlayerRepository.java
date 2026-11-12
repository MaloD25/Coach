
package com.malo.coach.catalog.player;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerRepository extends JpaRepository<Player, Long> {

    Optional<Player> findBySourceAndSourcePlayerId(
            String source,
            String sourcePlayerId
    );
}
