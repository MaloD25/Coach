
package com.malo.coach.club;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import java.util.Set;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClubRepository extends JpaRepository<Club, Long> {

    Optional<Club> findByOwner_Id(Long userId);

    boolean existsByOwner_Id(Long userId);

    Optional<Club> findByOwner_Email(String email);

    @EntityGraph(attributePaths = "kits")
    Optional<Club> findWithKitsByOwner_Email(String email);

    @EntityGraph(attributePaths = "squadPlayers.realClub")
    Optional<Club> findWithSquadPlayersByOwner_Email(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Club c where c.owner.email = :email")
    Optional<Club> findByOwnerEmailForUpdate(@Param("email") String email);

    @Query("select p.id from Club c join c.squadPlayers p where c.id = :clubId")
    Set<Long> findSquadPlayerIds(@Param("clubId") Long clubId);
}
