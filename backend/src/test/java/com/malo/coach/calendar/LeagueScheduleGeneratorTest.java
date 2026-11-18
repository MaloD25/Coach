package com.malo.coach.calendar;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LeagueScheduleGeneratorTest {

    private static final List<Long> TEAMS =
            List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L);

    private final LeagueScheduleGenerator generator = new LeagueScheduleGenerator();

    @Test
    void schedulesFourMatchesPerRoundAndEveryTeamPlaysOnce() {
        var fixtures = generator.generate(TEAMS);

        assertEquals(56, fixtures.size());

        for (int round = 1; round <= 14; round++) {
            int currentRound = round;

            var matches = fixtures.stream()
                    .filter(match -> match.round() == currentRound)
                    .toList();

            assertEquals(4, matches.size(), "Journée " + round);

            Set<Long> participants = new HashSet<>();
            for (var match : matches) {
                assertTrue(participants.add(match.homeTeamId()), "Équipe déjà programmée");
                assertTrue(participants.add(match.awayTeamId()), "Équipe déjà programmée");
            }

            assertEquals(Set.copyOf(TEAMS), participants);
        }
    }

    @Test
    void everyPairMeetsOnceInEachDirection() {
        var fixtures = generator.generate(TEAMS);

        for (long home : TEAMS) {
            for (long away : TEAMS) {
                if (home == away) continue;

                long meetings = fixtures.stream()
                        .filter(match -> match.homeTeamId() == home
                                && match.awayTeamId() == away)
                        .count();

                assertEquals(1L, meetings, home + " reçoit " + away);
            }
        }
    }

    @Test
    void pilotTeamsNeverPlayThreeConsecutiveMatchesAtTheSameVenueType() {
        var fixtures = generator.generate(TEAMS);

        for (long team : TEAMS) {
            Boolean previousAtHome = null;
            int streak = 0;

            for (var match : fixtures) {
                if (match.homeTeamId() != team && match.awayTeamId() != team) continue;

                boolean atHome = match.homeTeamId() == team;
                streak = previousAtHome != null && previousAtHome == atHome
                        ? streak + 1
                        : 1;
                previousAtHome = atHome;

                assertTrue(streak <= 2, "Équipe " + team + ", journée " + match.round());
            }
        }
    }

    @Test
    void sameTeamsInTheSameOrderProduceTheSameSchedule() {
        assertEquals(generator.generate(TEAMS), generator.generate(TEAMS));
    }

    @Test
    void rejectsAnOddNumberOfTeamsOrDuplicateIds() {
        assertThrows(IllegalArgumentException.class,
                () -> generator.generate(List.of(1L, 2L, 3L)));
        assertThrows(IllegalArgumentException.class,
                () -> generator.generate(List.of(1L, 1L, 2L, 3L)));
    }
}