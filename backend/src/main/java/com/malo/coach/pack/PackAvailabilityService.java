package com.malo.coach.pack;

import com.malo.coach.club.ClubRepository;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.malo.coach.club.Club;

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

                    PackStock stock = currentStock(club, latest, Instant.now());
                    boolean available = stock.availablePacks() > 0;

                    return new Status(
                            available,
                            available ? null : stock.nextRefillAt(),
                            latest.map(PackOpening::getNextPackNumber).orElse(1L),
                            stock.availablePacks(),
                            stock.nextRefillAt());
                });
    }

    static PackStock currentStock(Club club, Optional<PackOpening> latest, Instant now) {
        return latest
                .map(PackOpening::getStockAfterOpening)
                .orElseGet(() -> PackStock.initial(club.getCreatedAt().toInstant()))
                .at(now);
    }

    record Status(
            boolean available,
            Instant nextAvailableAt,
            long packNumber,
            int availablePacks,
            Instant nextRefillAt) {
    }
}