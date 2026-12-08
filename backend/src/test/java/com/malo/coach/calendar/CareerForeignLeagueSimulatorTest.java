package com.malo.coach.calendar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import com.malo.coach.calendar.CareerForeignLeagueSimulator.Team;
import com.malo.coach.calendar.CareerOpponentRosterService.SnapshotPlayer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CareerForeignLeagueSimulatorTest {
    @ParameterizedTest
    @ValueSource(ints = {3, 18, 20})
    void generatesReproducibleDoubleRoundRobinWithOnlyStarterPerformances(int size) {
        var lineups = new CareerOpponentLineupService();
        var simulator = new CareerForeignLeagueSimulator(null, null, null, lineups, new MatchScoreSimulator(), null, null);
        var clubs = LongStream.rangeClosed(1, size).boxed().toList();
        var teams = clubs.stream().collect(Collectors.toMap(id -> id, id -> Team.from(id,
                lineups.select(LongStream.rangeClosed(1, 13).mapToObj(index -> new SnapshotPlayer(
                        id * 100 + index, id * 100 + index, "Joueur " + index, index == 1 ? "G" : "BU", (short) 80))
                        .toList()))));
        var start = LocalDate.of(2026, 8, 15);
        var results = simulator.play(start, clubs, teams, 2026L);
        assertEquals(results, simulator.play(start, clubs, teams, 2026L));
        assertFalse(results.equals(simulator.play(start, clubs, teams, 2027L)));
        assertEquals(size * (size - 1), results.size());

        var played = new HashSet<List<Long>>();
        var perRound = results.stream().collect(Collectors.groupingBy(match -> match.round()));
        for (var matches : perRound.values()) {
            var roundTeams = new HashSet<Long>();
            for (var match : matches) {
                assertTrue(roundTeams.add(match.home().team()));
                assertTrue(roundTeams.add(match.away().team()));
                assertTrue(played.add(List.of(match.home().team(), match.away().team())));
                assertEquals(start.plusDays(match.round() - 1L), match.date());
                for (var side : List.of(match.home(), match.away())) {
                    assertEquals(11, side.players().size());
                    assertEquals(side.goals(), side.players().stream().mapToInt(player -> player.goals()).sum());
                    assertTrue(side.players().stream().allMatch(player -> player.minutes() == 90 && player.saves() == null));
                    assertEquals(teams.get(side.team()).players().stream().map(player -> player.number()).toList(),
                            side.players().stream().map(player -> player.number()).toList());
                }
            }
        }
        for (long club : clubs) {
            assertEquals(size - 1, results.stream().filter(match -> match.home().team() == club).count());
            assertEquals(size - 1, results.stream().filter(match -> match.away().team() == club).count());
        }
    }

    @Test
    void ranksByPointsGoalDifferenceGoalsNameThenId() {
        var clubs = List.of(new ForeignLeagueTable.Club(1, "Zulu"), new ForeignLeagueTable.Club(2, "Beta"),
                new ForeignLeagueTable.Club(3, "Alpha"), new ForeignLeagueTable.Club(4, "Alpha"),
                new ForeignLeagueTable.Club(5, "Theta"), new ForeignLeagueTable.Club(6, "Omega"));
        var table = new ForeignLeagueTable(clubs);
        table.record(1, 6, 2, 0);
        table.record(2, 6, 3, 2);
        table.record(3, 6, 2, 1);
        table.record(4, 6, 2, 1);
        table.record(5, 6, 0, 0);
        var standings = table.standings();
        assertEquals(List.of(1L, 2L, 3L, 4L, 5L, 6L),
                standings.stream().map(ForeignLeagueTable.Standing::clubId).toList());
        assertEquals(new ForeignLeagueTable.Standing(6, 6, "Omega", 5, 0, 1, 4, 4, 9, -5, 1),
                standings.getLast());
    }
}
