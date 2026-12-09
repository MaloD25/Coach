package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

import com.malo.coach.calendar.LiveMatchEngine.Event;
import com.malo.coach.calendar.LiveMatchEngine.Lineup;
import com.malo.coach.calendar.LiveMatchEngine.Side;
import com.malo.coach.calendar.LiveMatchEngine.State;
import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.club.LineupFormation;
import com.malo.coach.club.SquadPlayerResponse;
import org.junit.jupiter.api.Test;

import static com.malo.coach.calendar.LiveMatchEngine.EventType.RED_CARD;
import static com.malo.coach.calendar.LiveMatchEngine.EventType.SUBSTITUTION;
import static com.malo.coach.calendar.LiveMatchEngine.EventType.YELLOW_CARD;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OpponentSubstitutionsTest {
    private final LiveMatchEngine engine = new LiveMatchEngine();
    private final OpponentSubstitutions decision = new OpponentSubstitutions();

    @Test
    void favoursAttackWhenTrailingAndDefenceWhenLeading() {
        var team = team(player(20, "AG", 70), player(21, "DC", 70), player(22, "G", 99));
        var lineup = LiveMatchSessionService.toLineup(team);
        var state = new State(62, lineup, lineup, List.of(), 96);
        var attack = apply(state, team, -1, 0).events().getLast();
        var defence = apply(state, team, 1, 0).events().getLast();
        assertEquals(20L, attack.incomingPlayerId());
        assertEquals(1L, attack.playerId());
        assertEquals(21L, defence.incomingPlayerId());
        assertEquals(8L, defence.playerId());
    }

    @Test
    void protectsBookedPlayersAndUsesTheEffectiveRatingAtTheVacatedPosition() {
        var team = team(player(20, "MDC", 74), player(21, "AG", 70));
        var lineup = LiveMatchSessionService.toLineup(team);
        var booked = new Event(31, Side.AWAY, YELLOW_CARD, 4L, null);
        var next = apply(new State(60, lineup, lineup, List.of(booked), 96), team, 0, 0);
        var change = next.events().getLast();
        assertEquals(SUBSTITUTION, change.type());
        assertEquals(4L, change.playerId());
        assertEquals(20L, change.incomingPlayerId());
        var incoming = next.away().starters().stream().filter(player -> player.id() == 20).findFirst().orElseThrow();
        assertEquals(LiveMatchSetupService.toEnginePlayer(team.squad().get(11), "MC"), incoming);
        assertTrue(next.away().bench().stream().noneMatch(player -> player.id() == incoming.id()));

        var rows = CareerMatchPerformanceService.fromEvents(team, next, Side.AWAY, false);
        assertEquals(60, rows.stream().filter(row -> row.number() == 4).findFirst().orElseThrow().minutes());
        assertEquals(36, rows.stream().filter(row -> row.number() == 12).findFirst().orElseThrow().minutes());
        assertEquals(lineup, next.home());
    }

    @Test
    void allowsDifferentWindowsButRejectsWeakerPlayersAndHonoursTheFiveChangeLimit() {
        var team = team(player(20, "AG", 52), player(21, "DC", 51));
        var lineup = LiveMatchSessionService.toLineup(team);
        var current = new State(55, lineup, lineup, List.of(), 96);
        assertSame(current, apply(current, team, -1, 0));
        assertTrue(OpponentSubstitutions.chance(45, 96, -1) > OpponentSubstitutions.chance(45, 96, 0));
        assertTrue(OpponentSubstitutions.chance(55, 96, 0) > 0);
        assertTrue(OpponentSubstitutions.chance(85, 96, 0) > 0);
        assertTrue(OpponentSubstitutions.chance(111, 96, 0) > 0);
        assertEquals(0, OpponentSubstitutions.chance(50, 96, -1));
        assertEquals(0, OpponentSubstitutions.chance(90, 96, 0));

        var exhausted = IntStream.range(0, 5)
                .mapToObj(index -> new Event(45 + index, Side.AWAY, SUBSTITUTION, index + 1L, index + 30L)).toList();
        var positive = team(player(20, "AG", 88));
        var positiveLineup = LiveMatchSessionService.toLineup(positive);
        var full = new State(80, positiveLineup, positiveLineup, exhausted, 96);
        assertSame(full, apply(full, positive, -1, 0));
        var ended = new State(126, positiveLineup, positiveLineup, List.of(), 126);
        assertSame(ended, apply(ended, positive, -1, 0));
    }

    @Test
    void bringsOnARealKeeperForAnOutfielderWithoutRestoringTheDismissedPlayer() {
        var team = team(player(20, "G", 85), player(21, "G", 82), player(22, "DC", 80));
        var lineup = LiveMatchSessionService.toLineup(team);
        var sentOff = lineup.dismiss(11);
        var next = apply(new State(21, lineup, sentOff, List.of(new Event(21, Side.AWAY, RED_CARD, 11, null)), 96),
                team, 0, 1);
        var change = next.events().getLast();
        assertEquals(SUBSTITUTION, change.type());
        assertEquals(20L, next.away().goalkeeperId());
        assertEquals(10, next.away().starters().size());
        assertFalse(next.away().starters().stream().anyMatch(player -> player.id() == 11));
        assertTrue(next.away().starters().stream().anyMatch(player -> player.id() == sentOff.goalkeeperId()));
        assertEquals(4, next.substitutionsRemaining(Side.AWAY));
        assertEquals("G", LiveMatchSessionService.activePositions(team, next, Side.AWAY).get(20L));
    }

    @Test
    void dependsOnTheMinuteDrawAndSpacesOrdinaryChanges() {
        var team = team(player(20, "AG", 82), player(21, "AD", 83), player(22, "DC", 82));
        var lineup = LiveMatchSessionService.toLineup(team);
        var start = new State(55, lineup, lineup, List.of(), 96);
        assertSame(start, apply(start, team, 0, 1));
        var updated = apply(start, team, 0, 0);
        var shortlyAfter = new State(60, lineup, updated.away(), updated.events(), 96);
        assertSame(shortlyAfter, apply(shortlyAfter, team, 0, 0));
        var later = new State(72, lineup, updated.away(), updated.events(), 96);
        assertEquals(2, apply(later, team, 0, 0).events().size());
    }

    @Test
    void canUseTheBenchAtHalfTimeAndDuringExtraTime() {
        var team = team(player(20, "AG", 82), player(21, "DC", 81));
        var lineup = LiveMatchSessionService.toLineup(team);
        var halfTime = apply(new State(45, lineup, lineup, List.of(), 96), team, 0, 0);
        var extraTime = apply(new State(111, lineup, halfTime.away(), halfTime.events(), 126), team, 0, 0);

        assertEquals(List.of(45, 111), extraTime.events().stream().map(Event::minute).toList());
        assertEquals(3, extraTime.substitutionsRemaining(Side.AWAY));
    }

    private State apply(State state, LiveMatchSessionService.Team team, int score, double draw) {
        var random = mock(RandomGenerator.class);
        when(random.nextDouble()).thenReturn(draw);
        return decision.apply(engine, state, team, Side.AWAY, 96, score, random);
    }

    private static LiveMatchSessionService.Team team(SquadPlayerResponse... bench) {
        var starters = IntStream.range(0, LineupFormation.POSITIONS.size())
                .mapToObj(index -> player(index + 1L, LineupFormation.POSITIONS.get(index), 70)).toList();
        var squad = new ArrayList<>(starters);
        squad.addAll(List.of(bench));
        return new LiveMatchSessionService.Team(squad, starters.stream().map(SquadPlayerResponse::id).toList(),
                null, LineupFormation.POSITIONS, null);
    }

    private static SquadPlayerResponse player(long id, String position, int grade) {
        return new SquadPlayerResponse(id, "Joueur " + id, position, (short) grade, CardTier.TITULAIRE);
    }
}
