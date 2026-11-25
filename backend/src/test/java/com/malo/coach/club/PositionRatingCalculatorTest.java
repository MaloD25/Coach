
package com.malo.coach.club;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PositionRatingCalculatorTest {

    @Test
    void keepsFullRatingAtNaturalPosition() {

        for (String position : List.of(
                "G", "DG", "DC", "DD", "MDC",
                "MC", "MOC", "AG", "BU", "AD")) {

            assertEquals(
                    90,
                    PositionRatingCalculator.effectiveRating(
                            90,
                            position,
                            position),
                    position);
        }
    }

    @Test
    void appliesExpectedPenaltiesToRightWinger() {

        assertEquals(
                90,
                PositionRatingCalculator.effectiveRating(
                        90, "AD", "AD"));

        assertEquals(
                89,
                PositionRatingCalculator.effectiveRating(
                        90, "AD", "AG"));

        assertEquals(
                86,
                PositionRatingCalculator.effectiveRating(
                        90, "AD", "BU"));

        assertEquals(
                82,
                PositionRatingCalculator.effectiveRating(
                        90, "AD", "MOC"));

        assertEquals(
                78,
                PositionRatingCalculator.effectiveRating(
                        90, "AD", "MC"));

        assertEquals(
                60,
                PositionRatingCalculator.effectiveRating(
                        90, "AD", "DC"));
    }

    @Test
    void usesSymmetricPenaltiesForOppositeWings() {

        assertEquals(
                PositionRatingCalculator.effectiveRating(
                        90, "AD", "AG"),
                PositionRatingCalculator.effectiveRating(
                        90, "AG", "AD"));
    }

    @Test
    void neverProducesNegativeRating() {

        assertEquals(
                0,
                PositionRatingCalculator.effectiveRating(
                        20, "AD", "DC"));
    }

    @Test
    void rejectsInvalidBaseRating() {

        assertThrows(
                IllegalArgumentException.class,
                () -> PositionRatingCalculator.effectiveRating(
                        -1, "AD", "AD"));

        assertThrows(
                IllegalArgumentException.class,
                () -> PositionRatingCalculator.effectiveRating(
                        101, "AD", "AD"));
    }

    @Test
    void rejectsUnknownPositions() {

        assertThrows(
                IllegalArgumentException.class,
                () -> PositionRatingCalculator.effectiveRating(
                        90, "INVALID", "AD"));

        assertThrows(
                IllegalArgumentException.class,
                () -> PositionRatingCalculator.effectiveRating(
                        90, "AD", null));
    }

    @Test
    void preventsGoalkeeperFromPlayingOutfield() {

        assertThrows(
                IllegalArgumentException.class,
                () -> PositionRatingCalculator.effectiveRating(
                        90, "G", "DC"));

        assertThrows(
                IllegalArgumentException.class,
                () -> PositionRatingCalculator.effectiveRating(
                        90, "DC", "G"));
    }
}
