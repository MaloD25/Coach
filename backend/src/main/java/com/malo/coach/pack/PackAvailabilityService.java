package com.malo.coach.pack;

import com.malo.coach.club.ClubRepository;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PackAvailabilityService {

    private final ClubRepository clubs;
    private final PackOpeningRepository openings;

    PackAvailabilityService(ClubRepository clubs, PackOpeningRepository openings) {
        this.clubs = clubs;
        this.openings = openings;
    }

    @Transactional(readOnly = true)
    public Optional<Status> getAvailability(String ownerEmail) {
        return clubs.findByOwner_Email(ownerEmail)
                .map(club -> {
                    var latest = openings
                            .findFirstByClub_IdOrderByPackNumberDesc(club.getId());

                    var availability = PackAvailability.evaluate(
                            Instant.now(), latest.map(PackOpening::getOpenedAt));

                    return new Status(
                            availability.available(),
                            availability.nextAvailableAt(),
                            latest.map(PackOpening::getNextPackNumber).orElse(1L));
                });
    }

    record Status(boolean available, Instant nextAvailableAt, long packNumber) {
    }
}