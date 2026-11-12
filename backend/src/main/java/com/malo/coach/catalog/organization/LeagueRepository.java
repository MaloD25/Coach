
package com.malo.coach.catalog.organization;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LeagueRepository
        extends JpaRepository<League, Long> {

    Optional<League> findBySourceAndSourceLeagueId(
            String source,
            String sourceLeagueId
    );
}
