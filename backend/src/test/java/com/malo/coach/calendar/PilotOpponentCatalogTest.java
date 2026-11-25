
package com.malo.coach.calendar;

import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class PilotOpponentCatalogTest {

    @Test
    void containsSevenOpponents() {

        assertEquals(
                7,
                PilotOpponentCatalog.all().size());
    }

    @Test
    void returnsExpectedRatings() {

        assertEquals(
                86,
                PilotOpponentCatalog.ratingFor("FC Valmont"));

        assertEquals(
                69,
                PilotOpponentCatalog.ratingFor("AS Lormont"));

        assertEquals(
                80,
                PilotOpponentCatalog.ratingFor("AC Rivière"));
    }

    @Test
    void containsNoDuplicateNames() {

        var names = PilotOpponentCatalog.names();

        assertEquals(
                names.size(),
                new HashSet<>(names).size());
    }

    @Test
    void allRatingsAreValid() {

        assertTrue(
                PilotOpponentCatalog.all().stream()
                        .allMatch(opponent ->
                                opponent.rating() >= 0
                                && opponent.rating() <= 100));
    }

    @Test
    void rejectsUnknownOpponent() {

        assertThrows(
                IllegalArgumentException.class,
                () -> PilotOpponentCatalog.ratingFor(
                        "Club inexistant"));
    }

    @Test
    void rejectsInvalidOpponentDefinition() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new PilotOpponentCatalog.Opponent(
                        "", 80));

        assertThrows(
                IllegalArgumentException.class,
                () -> new PilotOpponentCatalog.Opponent(
                        "FC Test", 110));
    }
}
