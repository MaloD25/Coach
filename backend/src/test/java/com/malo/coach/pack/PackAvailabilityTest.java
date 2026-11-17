package com.malo.coach.pack;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackAvailabilityTest {

    private static final Instant OPENED_AT = Instant.parse("2026-11-17T14:00:00Z");

    @Test
    void firstPackIsImmediatelyAvailable() {
        PackAvailability availability =
                PackAvailability.evaluate(OPENED_AT, Optional.empty());

        assertTrue(availability.available());
        assertNull(availability.nextAvailableAt());
    }

    @ParameterizedTest
    @CsvSource({
        "1199, false",
        "1200, true",
        "1201, true"
    })
    void nextPackBecomesAvailableExactlyTwentyMinutesAfterOpening(
            long elapsedSeconds,
            boolean expectedAvailable) {

        PackAvailability availability = PackAvailability.evaluate(
                OPENED_AT.plusSeconds(elapsedSeconds),
                Optional.of(OPENED_AT)
        );

        assertEquals(expectedAvailable, availability.available());
        assertEquals(
                Instant.parse("2026-11-17T14:20:00Z"),
                availability.nextAvailableAt()
        );
    }
}