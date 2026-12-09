package com.malo.coach.calendar;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

import com.malo.coach.calendar.LiveMatchEngine.Lineup;
import com.malo.coach.calendar.LiveMatchEngine.Player;
import com.malo.coach.calendar.LiveMatchEngine.Role;
import com.malo.coach.calendar.LiveMatchEngine.Side;
import com.malo.coach.calendar.LiveMatchEngine.State;
import com.malo.coach.calendar.LiveMatchSessionService.Team;
import com.malo.coach.club.SquadPlayerResponse;

final class OpponentSubstitutions {
    private static final int MIN_GAP = 7;
    private static final int MAX_RATING_LOSS = 5;
    private static final Comparator<Change> CHANGE_ORDER = Comparator.comparingInt(Change::priority).reversed()
            .thenComparingLong(Change::outgoingId).thenComparingLong(change -> change.incoming().id());

    State apply(LiveMatchEngine engine, State state, Team team, Side side, int regulationEnd,
            int scoreDifference, RandomGenerator random) {
        Lineup lineup = side == Side.HOME ? state.home() : state.away();
        if (state.finished() || lineup.bench().isEmpty() || state.substitutionsRemaining(side) == 0) return state;

        if (lineup.goalkeeper().role() != Role.GOALKEEPER) {
            var goalkeeper = lineup.bench().stream().filter(player -> player.role() == Role.GOALKEEPER)
                    .min(Comparator.comparingInt(Player::rating).reversed().thenComparingLong(Player::id))
                    .orElse(null);
            if (goalkeeper != null) {
                var outgoing = lineup.starters().stream().filter(player -> player.id() != lineup.goalkeeperId())
                        .min(Comparator.comparingInt((Player player) -> player.rating()
                                - bookingPriority(state, side, player.id())).thenComparingLong(Player::id))
                        .orElseThrow();
                return engine.bringOnGoalkeeper(state, side, outgoing.id(), goalkeeper);
            }
        }

        double chance = chance(state.minute(), regulationEnd, scoreDifference);
        if (chance == 0 || !hasGap(state, side)
                || random.nextDouble() >= chance) return state;

        var bench = eligibleBench(team, lineup);
        var positions = LiveMatchSessionService.activePositions(team, state, side);
        var change = select(state, side, lineup, positions, bench, scoreDifference);
        return change == null ? state : engine.substitute(state, side, change.outgoingId(),
                change.incoming().id(), change.incoming());
    }

    static double chance(int minute, int regulationEnd, int scoreDifference) {
        if (minute == 45) return scoreDifference == 0 ? .12 : .23;
        if (minute >= 55 && minute <= 85) return scoreDifference == 0 ? .10 : .16;
        int extra = minute - regulationEnd;
        if (extra == 15) return .24;
        return extra >= 5 && extra <= 24 ? .10 : 0;
    }

    private static boolean hasGap(State state, Side side) {
        return state.events().stream().noneMatch(event -> event.side() == side
                && event.type() == LiveMatchEngine.EventType.SUBSTITUTION
                && state.minute() - event.minute() < MIN_GAP);
    }

    private static List<SquadPlayerResponse> eligibleBench(Team team, Lineup lineup) {
        return team.squad().stream().filter(player -> !"G".equals(player.position()))
                .filter(player -> lineup.bench().stream().anyMatch(available -> available.id() == player.id()))
                .toList();
    }

    private static Change select(State state, Side side, Lineup lineup, Map<Long, String> positions,
            List<SquadPlayerResponse> bench, int scoreDifference) {
        Change best = null;
        for (var outgoing : lineup.starters()) {
            if (outgoing.id() == lineup.goalkeeperId()) continue;
            int preference = bookingPriority(state, side, outgoing.id()) + tacticalPriority(outgoing.role(), scoreDifference);
            for (var substitute : bench) {
                var incoming = LiveMatchSetupService.toEnginePlayer(substitute, positions.get(outgoing.id()));
                int gain = incoming.rating() - outgoing.rating();
                if (gain < -MAX_RATING_LOSS || gain + preference < 0) continue;
                var change = new Change(outgoing.id(), incoming, gain + preference);
                if (best == null || CHANGE_ORDER.compare(change, best) < 0) best = change;
            }
        }
        return best;
    }

    private static int bookingPriority(State state, Side side, long playerId) {
        return state.yellowCardsFor(side, playerId) > 0 ? 8 : 0;
    }

    private static int tacticalPriority(Role role, int scoreDifference) {
        if (scoreDifference == 0) return 0;
        if (role == Role.MIDFIELDER) return 2;
        return (scoreDifference < 0 && role == Role.FORWARD) || (scoreDifference > 0 && role == Role.DEFENDER) ? 6 : 0;
    }

    private record Change(long outgoingId, Player incoming, int priority) {}
}
