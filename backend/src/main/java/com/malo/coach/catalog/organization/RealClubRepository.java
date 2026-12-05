
package com.malo.coach.catalog.organization;

import java.util.Optional;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RealClubRepository
        extends JpaRepository<RealClub, Long> {

    List<RealClub> findByLeague_IdIn(Collection<Long> leagueIds);

    Optional<RealClub> findBySourceAndSourceClubId(
            String source,
            String sourceClubId
    );
}
