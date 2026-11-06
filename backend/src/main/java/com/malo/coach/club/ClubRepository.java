
package com.malo.coach.club;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ClubRepository extends JpaRepository<Club, Long> {

    Optional<Club> findByOwner_Id(Long userId);

    boolean existsByOwner_Id(Long userId);

    Optional<Club> findByOwner_Email(String email);
}
