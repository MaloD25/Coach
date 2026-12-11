
package com.malo.coach.calendar;

import java.util.Objects;
import java.util.random.RandomGenerator;

import org.springframework.stereotype.Component;

@Component
final class MatchScoreSimulator {

    private static final double HOME_EXPECTED_GOALS = 1.35;
    private static final double AWAY_EXPECTED_GOALS = 1.20;

    private static final double STRENGTH_IMPACT = 0.085;

    private static final double MIN_EXPECTED_GOALS = 0.25;
    private static final double MAX_EXPECTED_GOALS = 3.50;

    Score simulate(
            double homeStrength,
            double awayStrength,
            RandomGenerator random) {
        return simulate(homeStrength, awayStrength, random, false, 90);
    }

    Score simulate(double homeStrength, double awayStrength, RandomGenerator random, boolean neutralVenue, int minutes) {

        validateStrength(homeStrength);
        validateStrength(awayStrength);
        Objects.requireNonNull(random, "Le hasard est obligatoire.");

        double difference = homeStrength - awayStrength;

        double expectedHome = Math.clamp(
                (neutralVenue ? (HOME_EXPECTED_GOALS + AWAY_EXPECTED_GOALS) / 2 : HOME_EXPECTED_GOALS)
                        + difference * STRENGTH_IMPACT,
                MIN_EXPECTED_GOALS,
                MAX_EXPECTED_GOALS);

        double expectedAway = Math.clamp(
                (neutralVenue ? (HOME_EXPECTED_GOALS + AWAY_EXPECTED_GOALS) / 2 : AWAY_EXPECTED_GOALS)
                        - difference * STRENGTH_IMPACT,
                MIN_EXPECTED_GOALS,
                MAX_EXPECTED_GOALS);

        return new Score(
                drawGoals(expectedHome * (minutes / 90.0), random),
                drawGoals(expectedAway * (minutes / 90.0), random));
    }

    private static int drawGoals(
            double expectedGoals,
            RandomGenerator random) {

        // Tirage selon une distribution de Poisson.
        double threshold = Math.exp(-expectedGoals);
        double product = 1.0;
        int draws = 0;

        do {
            draws++;
            product *= random.nextDouble();
        } while (product > threshold);

        return draws - 1;
    }

    private static void validateStrength(double strength) {
        if (!Double.isFinite(strength)
                || strength < 0
                || strength > 100) {
            throw new IllegalArgumentException(
                    "La puissance doit être comprise entre 0 et 100.");
        }
    }

    record Score(int homeGoals, int awayGoals) {

        Score {
            if (homeGoals < 0 || awayGoals < 0) {
                throw new IllegalArgumentException(
                        "Un score ne peut pas être négatif.");
            }
        }
    }
}
