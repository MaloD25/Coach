
package com.malo.coach.catalog.organization;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RealClubRepository
        extends JpaRepository<RealClub, Long> {

    Optional<RealClub> findBySourceAndSourceClubId(
            String source,
            String sourceClubId
    );
}
