
package com.malo.coach.calendar;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class MatchEngineBalanceTest {

    private final MatchScoreSimulator quick =
            new MatchScoreSimulator();

    private final LiveMatchEngine live =
            new LiveMatchEngine();

    @Test
    void balancedTeamsProduceComparableGoalAverages() {

        int simulations = 3000;

        var quickRandom = new Random(2026);
        var liveRandom = new Random(2027);

        var home = lineup(0, 80);
        var away = lineup(100, 80);

        int quickHomeGoals = 0;
        int quickAwayGoals = 0;

        int liveHomeGoals = 0;
        int liveAwayGoals = 0;

        for (int i = 0; i < simulations; i++) {

            // Simulation rapide.
            var quickScore = quick.simulate(
                    80, 80, quickRandom);

            quickHomeGoals += quickScore.homeGoals();
            quickAwayGoals += quickScore.awayGoals();

            // Simulation en direct jusqu'à la 90e minute.
            var liveResult = live.advance(
                    live.start(home, away),
                    90,
                    liveRandom);

            liveHomeGoals += liveResult.homeGoals();
            liveAwayGoals += liveResult.awayGoals();
        }

        double quickHomeAverage =
                (double) quickHomeGoals / simulations;

        double quickAwayAverage =
                (double) quickAwayGoals / simulations;

        double liveHomeAverage =
                (double) liveHomeGoals / simulations;

        double liveAwayAverage =
                (double) liveAwayGoals / simulations;

        System.out.printf(
                "Rapide : %.3f - %.3f%n",
                quickHomeAverage,
                quickAwayAverage);

        System.out.printf(
                "Direct : %.3f - %.3f%n",
                liveHomeAverage,
                liveAwayAverage);

        // Les moyennes doivent rester proches.
        assertEquals(
                quickHomeAverage,
                liveHomeAverage,
                0.20);

        assertEquals(
                quickAwayAverage,
                liveAwayAverage,
                0.20);

        // Léger avantage au domicile.
        assertTrue(liveHomeAverage > liveAwayAverage);
    }

    private static LiveMatchEngine.Lineup lineup(
            long offset,
            int rating) {

        var starters =
                new ArrayList<LiveMatchEngine.Player>();

        starters.add(new LiveMatchEngine.Player(
                offset + 1,
                LiveMatchEngine.Role.GOALKEEPER,
                rating));

        for (int i = 2; i <= 11; i++) {

            var role = i <= 5
                    ? LiveMatchEngine.Role.DEFENDER
                    : i <= 8
                            ? LiveMatchEngine.Role.MIDFIELDER
                            : LiveMatchEngine.Role.FORWARD;

            starters.add(new LiveMatchEngine.Player(
                    offset + i,
                    role,
                    rating));
        }

        return new LiveMatchEngine.Lineup(
                starters,
                List.of());
    }
}
