
package com.malo.coach.calendar;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class MatchScoreSimulatorTest {

    private final MatchScoreSimulator simulator =
            new MatchScoreSimulator();

    @Test
    void producesReproducibleScoresWithSameSeed() {

        var firstRandom = new Random(42);
        var secondRandom = new Random(42);

        for (int i = 0; i < 100; i++) {
            assertEquals(
                    simulator.simulate(80, 75, firstRandom),
                    simulator.simulate(80, 75, secondRandom));
        }
    }

    @Test
    void producesRealisticAverageGoalCount() {

        var random = new Random(2026);

        int totalGoals = 0;
        int simulations = 10_000;

        for (int i = 0; i < simulations; i++) {

            var score = simulator.simulate(
                    80, 80, random);

            totalGoals += score.homeGoals();
            totalGoals += score.awayGoals();
        }

        double average = (double) totalGoals / simulations;

        assertTrue(
                average > 2.3 && average < 2.8,
                "La moyenne de buts est anormale : " + average);
    }

    @Test
    void strongerHomeTeamWinsMoreOften() {

        var random = new Random(12345);

        int strongWins = 0;
        int weakWins = 0;

        for (int i = 0; i < 10_000; i++) {

            var score = simulator.simulate(
                    86, 69, random);

            if (score.homeGoals() > score.awayGoals()) {
                strongWins++;
            } else if (score.awayGoals() > score.homeGoals()) {
                weakWins++;
            }
        }

        assertTrue(
                strongWins > weakWins * 2,
                "L'équipe forte ne gagne pas assez souvent.");
    }

    @Test
    void strongerAwayTeamCanStillBeFavorite() {

        var random = new Random(54321);

        int strongWins = 0;
        int weakWins = 0;

        for (int i = 0; i < 10_000; i++) {

            var score = simulator.simulate(
                    69, 86, random);

            if (score.awayGoals() > score.homeGoals()) {
                strongWins++;
            } else if (score.homeGoals() > score.awayGoals()) {
                weakWins++;
            }
        }

        assertTrue(strongWins > weakWins);
    }

    @Test
    void rejectsInvalidTeamStrength() {

        assertThrows(
                IllegalArgumentException.class,
                () -> simulator.simulate(
                        -5, 80, new Random()));

        assertThrows(
                IllegalArgumentException.class,
                () -> simulator.simulate(
                        80, 110, new Random()));

        assertThrows(
                IllegalArgumentException.class,
                () -> simulator.simulate(
                        Double.NaN, 80, new Random()));
    }
}
