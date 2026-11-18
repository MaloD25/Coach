package com.malo.coach.pack;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

record PackAvailability(boolean available, Instant nextAvailableAt) {

    private static final Duration COOLDOWN = Duration.ofMinutes(20);

    static PackAvailability evaluate(Instant now, Optional<Instant> lastOpenedAt) {
        if (lastOpenedAt.isEmpty()) {
            return new PackAvailability(true, null);
        }

        Instant nextAvailableAt = lastOpenedAt.get().plus(COOLDOWN);
        return new PackAvailability(!now.isBefore(nextAvailableAt), nextAvailableAt);
    }
}