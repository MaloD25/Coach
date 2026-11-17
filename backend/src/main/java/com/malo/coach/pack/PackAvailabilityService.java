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
    public Optional<PackAvailability> getAvailability(String ownerEmail) {
        return clubs.findByOwner_Email(ownerEmail)
                .map(club -> {
                    var lastOpenedAt = openings
                            .findFirstByClub_IdOrderByOpenedAtDesc(club.getId())
                            .map(PackOpening::getOpenedAt);

                    return PackAvailability.evaluate(Instant.now(), lastOpenedAt);
                });
    }
}