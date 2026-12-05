package com.malo.coach.calendar;

import com.malo.coach.calendar.ChampionsLeagueKnockout.Match;
import com.malo.coach.calendar.ChampionsLeagueKnockout.OfficialResult;
import com.malo.coach.calendar.ChampionsLeagueKnockout.Round;
import com.malo.coach.calendar.MatchScoreSimulator.Score;
import com.malo.coach.calendar.NationalCupMatchResolver.PenaltyScore;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChampionsLeagueKnockoutTest {
    private final ChampionsLeagueKnockout knockout = new ChampionsLeagueKnockout();
    private final List<CareerLeagueStanding> standings = IntStream.rangeClosed(1, 24)
            .mapToObj(rank -> new CareerLeagueStanding(rank, 100 + rank, "Club " + rank, rank == 1,
                    6, 2, 2, 2, 6, 6, 0, 8, null))
            .toList();
    private final ChampionsLeaguePhaseService.Table complete = new ChampionsLeaguePhaseService.Table(standings, true);

    @Test
    void refusesToCreateTheBracketBeforeTheLeaguePhaseCloses() {
        assertThrows(IllegalStateException.class, () -> knockout.build(
                new ChampionsLeaguePhaseService.Table(standings, false), List.of()));
    }

    @Test
    void generatesTheEightSeededTiesWithTheHigherSeedAtHomeInTheReturnLeg() {
        var bracket = knockout.build(complete, List.of());
        var seeds = List.of(1, 8, 4, 5, 2, 7, 3, 6);
        assertEquals(8, bracket.ties().size());
        assertTrue(bracket.champion().isEmpty());
        for (int index = 0; index < seeds.size(); index++) {
            int better = seeds.get(index);
            int other = 17 - better;
            var tie = bracket.ties().get(index);
            assertEquals(Round.ROUND_OF_16, tie.round());
            assertEquals(index + 1, tie.slot());
            assertEquals(2, tie.matches().size());
            var first = tie.matches().getFirst();
            var second = tie.matches().getLast();
            assertEquals(List.of(other, better), List.of(first.home().position(), first.away().position()));
            assertEquals(List.of(better, other), List.of(second.home().position(), second.away().position()));
            assertEquals(first, tie.nextMatch().orElseThrow());
            assertTrue(tie.winner().isEmpty());
            assertFalse(second.neutralVenue());
        }
        assertTrue(bracket.ties().getFirst().matches().getFirst().playerControlled());
        assertFalse(bracket.ties().get(1).matches().getFirst().playerControlled());
    }

    @Test
    void qualifiesTheAggregateWinnerEvenWhenThatTeamLosesTheReturn() {
        var matches = knockout.build(complete, List.of()).ties().getFirst().matches();
        var first = score(matches.getFirst(), 0, 3);
        var second = score(matches.getLast(), 0, 1);
        assertThrows(IllegalArgumentException.class, () -> knockout.build(complete, List.of(second)));
        var afterFirst = knockout.build(complete, List.of(first)).ties().getFirst();
        assertTrue(afterFirst.winner().isEmpty());
        assertEquals(matches.getLast(), afterFirst.nextMatch().orElseThrow());
        var finished = knockout.build(complete, List.of(second, first)).ties().getFirst();
        assertEquals(new Score(3, 1), finished.aggregate().orElseThrow());
        assertEquals(1, finished.winner().orElseThrow().position());
        assertTrue(finished.nextMatch().isEmpty());
    }

    @Test
    void ignoresAwayGoalsAndRequiresExtraTimeBeforeAnyShootout() {
        var matches = knockout.build(complete, List.of()).ties().getFirst().matches();
        var first = score(matches.getFirst(), 1, 0);
        var second = matches.getLast();
        assertThrows(IllegalArgumentException.class, () -> knockout.build(complete, List.of(first, score(second, 2, 1))));
        assertThrows(IllegalArgumentException.class, () -> knockout.build(complete, List.of(first,
                new OfficialResult(second, new Score(2, 1), null, new PenaltyScore(4, 3)))));
        assertThrows(IllegalArgumentException.class, () -> knockout.build(complete, List.of(first,
                new OfficialResult(second, new Score(2, 1), new Score(0, 0), null))));

        // Le club classé premier n'a marqué aucun but à l'extérieur mais gagne en prolongation.
        var inExtraTime = knockout.build(complete, List.of(first,
                new OfficialResult(second, new Score(2, 1), new Score(1, 0), null))).ties().getFirst();
        assertEquals(new Score(3, 2), inExtraTime.aggregate().orElseThrow());
        assertEquals(1, inExtraTime.winner().orElseThrow().position());

        var penalties = new NationalCupMatchResolver().resolve(2, 2, new Random(42)).shootout();
        var afterShootout = knockout.build(complete, List.of(first,
                new OfficialResult(second, new Score(2, 1), new Score(0, 0), penalties))).ties().getFirst();
        assertEquals(new Score(2, 2), afterShootout.aggregate().orElseThrow());
        assertEquals(penalties.homeScored() > penalties.awayScored() ? 1 : 16,
                afterShootout.winner().orElseThrow().position());
    }

    @Test
    void replaysIdenticalResultsWithoutDuplicatingMatchesOrQualifications() {
        var first = knockout.build(complete, List.of()).ties().getFirst().matches().getFirst();
        var result = score(first, 0, 1);
        assertEquals(knockout.build(complete, List.of(result)), knockout.build(complete, List.of(result, result)));
        assertThrows(IllegalArgumentException.class, () -> knockout.build(complete, List.of(result, score(first, 1, 0))));
        var swapped = new Match(first.key(), first.away(), first.home());
        assertThrows(IllegalArgumentException.class, () -> knockout.build(complete, List.of(score(swapped, 0, 1))));
    }

    @Test
    void followsTheFixedBracketAndCompletesTwentyNineMatchesWithOneChampion() {
        List<OfficialResult> results = new ArrayList<>();
        var bracket = knockout.build(complete, results);

        for (var round : List.of(Round.ROUND_OF_16, Round.QUARTER_FINAL, Round.SEMI_FINAL)) {
            for (var tie : bracket.ties().stream().filter(t -> t.round() == round).toList()) {
                results.add(score(tie.matches().getFirst(), 1, 0));
                results.add(score(tie.matches().getLast(), 2, 0));
            }
            bracket = knockout.build(complete, results);
            assertTrue(bracket.champion().isEmpty());
        }
        assertEquals(List.of(List.of(1, 8), List.of(4, 5), List.of(2, 7), List.of(3, 6)),
                returnSeeds(bracket, Round.QUARTER_FINAL));
        assertEquals(List.of(List.of(1, 4), List.of(2, 3)), returnSeeds(bracket, Round.SEMI_FINAL));
        var finalTie = bracket.ties().getLast();
        assertEquals(Round.FINAL, finalTie.round());
        assertEquals(1, finalTie.matches().size());
        var finale = finalTie.matches().getFirst();
        assertTrue(finale.neutralVenue());
        assertEquals(List.of(1, 2), List.of(finale.home().position(), finale.away().position()));
        assertEquals(28, results.size());
        assertThrows(IllegalArgumentException.class, () -> knockout.build(complete, List.of(score(finale, 1, 0))));
        var finalResult = new OfficialResult(finale, new Score(0, 0), new Score(1, 1), new PenaltyScore(3, 4));
        results.add(finalResult);

        var finished = knockout.build(complete, results);
        assertEquals(15, finished.ties().size());
        var keys = finished.ties().stream().flatMap(tie -> tie.matches().stream()).map(Match::key).toList();
        assertEquals(29, keys.size());
        assertEquals(29, new HashSet<>(keys).size());
        assertEquals(2, finished.champion().orElseThrow().position());
        assertTrue(finished.ties().stream().allMatch(tie -> tie.winner().isPresent() && tie.nextMatch().isEmpty()));
        results.add(finalResult);
        assertEquals(finished, knockout.build(complete, results));
    }

    private static List<List<Integer>> returnSeeds(ChampionsLeagueKnockout.Bracket bracket, Round round) {
        return bracket.ties().stream().filter(t -> t.round() == round).map(t -> {
            var match = t.matches().getLast();
            return List.of(match.home().position(), match.away().position());
        }).toList();
    }

    private static OfficialResult score(Match match, int home, int away) {
        return new OfficialResult(match, new Score(home, away), null, null);
    }
}
