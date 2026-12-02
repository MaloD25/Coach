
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
    void appliesAllValidatedPenaltiesIncludingBothWingEquivalences() {
        List<List<String>> positions = List.of(
                List.of("DG"), List.of("DC"), List.of("DD"), List.of("MDC"), List.of("MC"),
                List.of("MOC"), List.of("AG", "MG"), List.of("BU"), List.of("AD", "MD"));
        int[][] expected = {
        {  0,  3,  2,  7, 10, 13, 10, 15, 13 },
        {  3,  0,  3,  3, 10, 15, 20, 20, 20 },
        {  2,  3,  0,  7, 10, 13, 13, 15, 10 },
        {  7,  5,  7,  0,  1,  7, 10, 13, 10 },
        { 10, 10, 10,  1,  0,  1,  7, 10,  7 },
        { 13, 15, 13,  4,  1,  0,  5,  5,  5 },
        { 10, 20, 13, 10,  7,  4,  0,  3,  2 },
        { 15, 20, 15, 13, 10,  5,  3,  0,  3 },
        { 13, 20, 10, 10,  7,  5,  2,  3,  0 }
        };
        for (int row = 0; row < positions.size(); row++) {
            for (int column = 0; column < positions.size(); column++) {
                for (String natural : positions.get(row)) {
                    for (String assigned : positions.get(column)) {
                        assertEquals(90 - expected[row][column],
                                PositionRatingCalculator.effectiveRating(90, natural, assigned),
                                natural + " -> " + assigned);
                    }
                }
            }
        }
    }

    @Test
    void ratesTheValidatedExampleForALeftWingerRated90() {
        var occupied = List.of("AG", "MG", "AD", "MD", "BU", "MOC", "MC", "MDC", "DG", "DD", "DC");
        assertEquals(List.of(90, 90, 88, 88, 87, 86, 83, 80, 80, 77, 70), occupied.stream()
                .map(position -> PositionRatingCalculator.effectiveRating(90, "AG", position)).toList());
    }

    @Test
    void neverProducesNegativeRating() {

        assertEquals(
                0,
                PositionRatingCalculator.effectiveRating(
                        19, "AD", "DC"));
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
