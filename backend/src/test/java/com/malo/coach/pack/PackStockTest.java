package com.malo.coach.pack;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PackStockTest {

    private static final Instant START = Instant.parse("2026-11-17T16:00:00Z");

    @Test
    void firstPackIsOfferedImmediately() {
        PackStock stock = PackStock.initial(START);

        assertEquals(1, stock.availablePacks());
        assertEquals(START.plusSeconds(1200), stock.nextRefillAt());
    }

    @Test
    void emptyStockGainsOnePackEveryTwentyMinutesUpToThree() {
        PackStock empty = PackStock.initial(START).consume(START);

        assertEquals(0, empty.at(START.plusSeconds(1199)).availablePacks());
        assertEquals(1, empty.at(START.plusSeconds(1200)).availablePacks());
        assertEquals(2, empty.at(START.plusSeconds(2400)).availablePacks());
        assertEquals(3, empty.at(START.plusSeconds(3600)).availablePacks());

        PackStock afterTwoHours = empty.at(START.plusSeconds(7200));
        assertEquals(3, afterTwoHours.availablePacks());
        assertNull(afterTwoHours.nextRefillAt());
    }

    @Test
    void openingDoesNotResetARefillAlreadyInProgress() {
        PackStock stock = PackStock.initial(START).consume(START.plusSeconds(900));

        assertEquals(0, stock.availablePacks());
        assertEquals(START.plusSeconds(1200), stock.nextRefillAt());
    }

    @Test
    void openingFromFullStockStartsANewTwentyMinuteRefill() {
        Instant openedAt = START.plusSeconds(3600);
        PackStock stock = PackStock.initial(START).consume(openedAt);

        assertEquals(2, stock.availablePacks());
        assertEquals(openedAt.plusSeconds(1200), stock.nextRefillAt());
    }

    @Test
    void cannotOpenWhenTheStockIsEmpty() {
        PackStock empty = PackStock.initial(START).consume(START);

        assertThrows(IllegalStateException.class,
                () -> empty.consume(START.plusSeconds(1199)));
    }
}
