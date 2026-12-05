package com.malo.coach.calendar;

import com.malo.coach.calendar.CareerOpponentRosterService.SnapshotPlayer;
import com.malo.coach.calendar.ChampionsLeaguePhaseService.Fixture;
import com.malo.coach.calendar.ChampionsLeaguePhaseService.Team;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChampionsLeaguePhaseServiceTest {
    private final CareerOpponentLineupService lineups = new CareerOpponentLineupService();
    private final MatchScoreSimulator simulator = new MatchScoreSimulator();
    private final ChampionsLeaguePhaseService phase = new ChampionsLeaguePhaseService(lineups, simulator);

    private final List<Team> teams = IntStream.rangeClosed(1, 24)
            .mapToObj(id -> new Team(id, id <= 2 ? "AC" : "Club " + id, id == 1, id == 1 ? null : (long) id))
            .toList();
    private final List<Fixture> fixtures = createFixtures();

    private List<Fixture> createFixtures() {
        List<Fixture> result = new ArrayList<>();
        for (int round = 0; round < 6; round++) {
            for (int slot = 0; slot < 12; slot++) {
                var left = teams.get(slot);
                var right = teams.get(12 + (slot + round) % 12);
                long id = result.size() + 1L;
                result.add(round % 2 == 0 ? new Fixture(id, left, right) : new Fixture(id, right, left));
            }
        }
        return result;
    }

    @Test
    void ranksAllTeamsFromZeroAndBreaksTiesByNameThenId() {
        var table = phase.standings(teams.reversed(), fixtures, List.of());

        assertEquals(24, table.standings().size());
        assertEquals(new CareerLeagueStanding(1, 1, "AC", true, 0, 0, 0, 0, 0, 0, 0, 0, null),
                table.standings().getFirst());
        assertEquals(2L, table.standings().get(1).teamId());
        assertTrue(table.standings().stream().allMatch(row -> row.played() == 0 && row.points() == 0));
        assertFalse(table.complete());
        assertTrue(table.qualified().isEmpty());
        assertTrue(table.eliminated().isEmpty());
    }

    @Test
    void calculatesIntermediateStatsAndCountsAnOfficialScoreOnlyOnce() {
        var first = new CareerFixtureScore(1, 3, 2);
        var scores = List.of(first, first, new CareerFixtureScore(2, 2, 1),
                new CareerFixtureScore(3, 4, 0), new CareerFixtureScore(4, 1, 1),
                new CareerFixtureScore(13, 1, 1), new CareerFixtureScore(25, 0, 2));
        var table = phase.standings(teams, fixtures, scores);
        var standings = table.standings();

        assertEquals(List.of(1L, 3L, 2L, 15L), standings.subList(0, 4).stream()
                .map(CareerLeagueStanding::teamId).toList());
        assertEquals(new CareerLeagueStanding(1, 1, "AC", true, 3, 1, 1, 1, 4, 5, -1, 4, null),
                standings.getFirst());
        assertEquals(12, standings.stream().mapToInt(CareerLeagueStanding::played).sum());
        assertFalse(table.complete());
        assertTrue(table.qualified().isEmpty());
        assertTrue(table.eliminated().isEmpty());
    }

    @Test
    void usesGoalDifferenceAndThenGoalsForBeforeName() {
        var standings = phase.standings(teams, fixtures, List.of(new CareerFixtureScore(1, 2, 1),
                new CareerFixtureScore(2, 3, 2), new CareerFixtureScore(3, 4, 0))).standings();
        assertEquals(List.of(3L, 2L, 1L), standings.subList(0, 3).stream()
                .map(CareerLeagueStanding::teamId).toList());
    }

    @Test
    void qualifiesExactlySixteenAfterAllFixturesHaveAnOfficialScore() {
        var scores = fixtures.stream().map(fixture -> new CareerFixtureScore(fixture.id(), 0, 0)).toList();
        var almost = new ArrayList<>(scores.subList(0, 71));
        almost.add(scores.getFirst());
        assertTrue(phase.standings(teams, fixtures, almost).qualified().isEmpty());

        var complete = phase.standings(teams, fixtures, scores);
        assertTrue(complete.complete());
        assertEquals(complete.standings().subList(0, 16), complete.qualified());
        assertEquals(complete.standings().subList(16, 24), complete.eliminated());
        assertTrue(complete.standings().stream().allMatch(row -> row.played() == 6 && row.points() == 6));
    }

    @Test
    void rejectsUnknownOrContradictoryScoresAndDuplicateFixtures() {
        assertThrows(IllegalArgumentException.class,
                () -> phase.standings(teams, fixtures, List.of(new CareerFixtureScore(73, 1, 0))));
        assertThrows(IllegalArgumentException.class, () -> phase.standings(teams, fixtures,
                List.of(new CareerFixtureScore(1, 1, 0), new CareerFixtureScore(1, 0, 1))));
        var duplicate = new ArrayList<>(fixtures);
        var first = fixtures.getFirst();
        duplicate.set(1, new Fixture(2, first.away(), first.home()));
        assertThrows(IllegalArgumentException.class, () -> phase.standings(teams, duplicate, List.of()));
    }

    @Test
    void simulatesOnlyUnplayedOpponentFixturesWithTheExistingLineupAndScoreMechanisms() {
        var matches = List.of(fixtures.get(0), fixtures.get(1), fixtures.get(2), fixtures.get(12));
        var official = List.of(new CareerFixtureScore(3, 1, 0));
        var snapshots = Map.of(2L, squad((short) 90), 14L, squad((short) 65));
        double home = lineups.select(snapshots.get(2L)).effectiveStrength();
        double away = lineups.select(snapshots.get(14L)).effectiveStrength();

        for (int seed = 0; seed < 20; seed++) {
            var expected = simulator.simulate(home, away, new Random(seed));
            var simulated = phase.simulateOpponents(matches, official, snapshots, new Random(seed));
            assertEquals(List.of(new CareerFixtureScore(2, expected.homeGoals(), expected.awayGoals())), simulated);
            assertEquals(simulated, phase.simulateOpponents(matches.reversed(), official, snapshots, new Random(seed)));
        }
        assertThrows(IllegalArgumentException.class, () -> phase.simulateOpponents(matches, official,
                Map.of(), new Random(42)));
    }

    private static List<SnapshotPlayer> squad(short rating) {
        var positions = List.of("AG", "BU", "AD", "MC", "MDC", "MOC", "DG", "DC", "DC", "DD", "G");
        return IntStream.range(0, positions.size())
                .mapToObj(index -> new SnapshotPlayer(index + 1L, index + 1L, "Joueur " + index,
                        positions.get(index), rating)).toList();
    }
}
