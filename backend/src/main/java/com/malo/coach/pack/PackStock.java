package com.malo.coach.pack;

import java.time.Duration;
import java.time.Instant;

record PackStock(int availablePacks, Instant nextRefillAt) {

    private static final int MAX_PACKS = 3;
    private static final Duration REFILL_INTERVAL = Duration.ofMinutes(20);

    static PackStock initial(Instant now) {
        return new PackStock(1, now.plus(REFILL_INTERVAL));
    }

    PackStock at(Instant now) {
        int packs = availablePacks;
        Instant next = nextRefillAt;

        while (packs < MAX_PACKS && !now.isBefore(next)) {
            packs++;
            next = next.plus(REFILL_INTERVAL);
        }

        return new PackStock(packs, packs == MAX_PACKS ? null : next);
    }

    PackStock consume(Instant now) {
        PackStock current = at(now);

        if (current.availablePacks() == 0) {
            throw new IllegalStateException("Aucun pack disponible.");
        }

        Instant next = current.nextRefillAt() == null
                ? now.plus(REFILL_INTERVAL)
                : current.nextRefillAt();

        return new PackStock(current.availablePacks() - 1, next);
    }
}