package com.malo.coach.calendar;

import java.util.Objects;
import java.util.Random;

final class NationalCupMatchResolver {

    private static final int KICKS_PER_TEAM = 5;
    private static final double PENALTY_SUCCESS_RATE = 0.75;

    Result resolve(int homeGoals, int awayGoals, Random random) {
        if (homeGoals < 0 || awayGoals < 0) {
            throw new IllegalArgumentException("Un score ne peut pas être négatif.");
        }

        Objects.requireNonNull(random, "Le générateur aléatoire est obligatoire.");

        if (homeGoals != awayGoals) {
            Side winner = homeGoals > awayGoals ? Side.HOME : Side.AWAY;
            return new Result(homeGoals, awayGoals, winner, null);
        }

        PenaltyScore shootout = simulateShootout(random);
        Side winner = shootout.homeScored() > shootout.awayScored()
                ? Side.HOME
                : Side.AWAY;

        return new Result(homeGoals, awayGoals, winner, shootout);
    }

    private PenaltyScore simulateShootout(Random random) {
        int home = 0;
        int away = 0;

        for (int pair = 0; pair < KICKS_PER_TEAM; pair++) {
            if (random.nextDouble() < PENALTY_SUCCESS_RATE) {
                home++;
            }

            int homeRemaining = KICKS_PER_TEAM - pair - 1;
            int awayRemaining = KICKS_PER_TEAM - pair;

            if (isDecided(home, away, homeRemaining, awayRemaining)) {
                break;
            }

            if (random.nextDouble() < PENALTY_SUCCESS_RATE) {
                away++;
            }

            if (isDecided(home, away, homeRemaining, awayRemaining - 1)) {
                break;
            }
        }

        // En mort subite, on simule directement la paire décisive.
        if (home == away) {
            if (random.nextBoolean()) {
                home++;
            } else {
                away++;
            }
        }

        return new PenaltyScore(home, away);
    }

    private boolean isDecided(int home, int away, int homeRemaining, int awayRemaining) {
        return home > away + awayRemaining || away > home + homeRemaining;
    }

    enum Side {
        HOME,
        AWAY
    }

    record PenaltyScore(int homeScored, int awayScored) {
    }

    record Result(int homeGoals, int awayGoals, Side winner, PenaltyScore shootout) {
    }
}