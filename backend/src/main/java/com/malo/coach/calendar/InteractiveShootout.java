package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.random.RandomGenerator;

import com.malo.coach.calendar.LiveMatchEngine.Lineup;
import com.malo.coach.calendar.LiveMatchEngine.Player;
import com.malo.coach.calendar.LiveMatchEngine.Side;
import com.malo.coach.calendar.NationalCupMatchResolver.PenaltyScore;
import static com.malo.coach.calendar.NationalCupMatchResolver.KICKS_PER_TEAM;

public final class InteractiveShootout {
    private static final double MISS_CHANCE = 0.08;
    private static final List<Direction> DIRECTIONS = List.of(Direction.values());
    private static final Comparator<Player> TAKER_ORDER =
            Comparator.comparingInt(Player::rating).reversed().thenComparingLong(Player::id);

    private InteractiveShootout() {}

    static Optional<Direction> parseDirection(String value) {
        return DIRECTIONS.stream().filter(direction -> direction.name().equals(value)).findFirst();
    }

    static Session start(Lineup home, Lineup away) {
        int size = Math.min(home.starters().size(), away.starters().size());
        return new Session(takers(home, size), takers(away, size), List.of());
    }

    private static List<Player> takers(Lineup lineup, int size) {
        var players = new ArrayList<>(lineup.starters().stream()
                .filter(player -> player.id() != lineup.goalkeeperId())
                .sorted(TAKER_ORDER)
                .limit(size - 1L)
                .toList());
        players.add(lineup.goalkeeper());
        return List.copyOf(players);
    }

    static double goalChance(boolean matched, int takerRating, int keeperRating) {
        return (matched ? 0.55 : 0.80) + Math.clamp((takerRating - keeperRating) * 0.0025, -0.10, 0.10);
    }

    static Outcome outcome(boolean matched, int takerRating, int keeperRating, double draw) {
        if (draw < goalChance(matched, takerRating, keeperRating)) return Outcome.GOAL;
        return draw >= 1 - MISS_CHANCE ? Outcome.MISS : Outcome.SAVED;
    }

    public enum Direction { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, CENTER }
    public enum Outcome { GOAL, SAVED, MISS }
    public enum Choice { SHOT, DIVE }

    public record Kick(int index, Side side, long takerId, long goalkeeperId,
            Direction shot, Direction dive, Outcome outcome) {}

    public record NextKick(int index, Side side, long takerId, long goalkeeperId, Choice choice) {}

    public record View(int home, int away, List<Kick> kicks, NextKick nextKick) {}

    record Session(List<Player> home, List<Player> away, List<Kick> kicks) {
        Session {
            home = List.copyOf(home);
            away = List.copyOf(away);
            kicks = List.copyOf(kicks);
        }

        Session submit(int index, boolean playerAtHome, Direction direction, RandomGenerator random) {
            if (index >= 0 && index < kicks.size()) {
                var existing = kicks.get(index);
                var original = shoots(existing.side(), playerAtHome) ? existing.shot() : existing.dive();
                if (original == direction) return this;
                throw conflict();
            }
            if (index != kicks.size() || complete()) throw conflict();
            var side = sideAt(index);
            var taker = takerAt(index, side);
            var goalkeeper = goalkeeperAgainst(side);
            var opponent = DIRECTIONS.get(random.nextInt(DIRECTIONS.size()));
            boolean userShoots = shoots(side, playerAtHome);
            var shot = userShoots ? direction : opponent;
            var dive = userShoots ? opponent : direction;
            var result = outcome(shot == dive, taker.rating(), goalkeeper.effectiveKeeperRating(), random.nextDouble());
            var played = new ArrayList<>(kicks);
            played.add(new Kick(index, side, taker.id(), goalkeeper.id(), shot, dive, result));
            return new Session(home, away, played);
        }

        View view(boolean playerAtHome) {
            var score = score();
            int index = kicks.size();
            var side = sideAt(index);
            var next = complete(score) ? null : new NextKick(index, side, takerAt(index, side).id(),
                    goalkeeperAgainst(side).id(), shoots(side, playerAtHome) ? Choice.SHOT : Choice.DIVE);
            return new View(score.homeScored(), score.awayScored(), kicks, next);
        }

        PenaltyScore score() {
            int homeGoals = 0;
            int awayGoals = 0;
            for (var kick : kicks) {
                if (kick.outcome() != Outcome.GOAL) continue;
                if (kick.side() == Side.HOME) homeGoals++;
                else awayGoals++;
            }
            return new PenaltyScore(homeGoals, awayGoals);
        }

        boolean complete() {
            return complete(score());
        }

        private boolean complete(PenaltyScore score) {
            int played = kicks.size();
            if (played >= KICKS_PER_TEAM * 2) return played % 2 == 0 && score.homeScored() != score.awayScored();
            return NationalCupMatchResolver.isDecided(score.homeScored(), score.awayScored(),
                    KICKS_PER_TEAM - (played + 1) / 2, KICKS_PER_TEAM - played / 2);
        }

        private Player takerAt(int index, Side side) {
            var order = side == Side.HOME ? home : away;
            return order.get((index / 2) % order.size());
        }

        private Player goalkeeperAgainst(Side side) {
            return (side == Side.HOME ? away : home).getLast();
        }
    }

    private static Side sideAt(int index) {
        return index % 2 == 0 ? Side.HOME : Side.AWAY;
    }

    private static boolean shoots(Side side, boolean playerAtHome) {
        return (side == Side.HOME) == playerAtHome;
    }

    private static CareerMatchSimulationService.MatchNotPlayableException conflict() {
        return new CareerMatchSimulationService.MatchNotPlayableException("Ce tir au but n’est plus disponible.");
    }
}
