package com.malo.coach.pack;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface PackOpeningRepository extends JpaRepository<PackOpening, Long> {

    Optional<PackOpening> findFirstByClub_IdOrderByOpenedAtDesc(Long clubId);
}