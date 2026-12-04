package com.malo.coach.calendar;

import com.malo.coach.calendar.CareerOpponentRosterService.SnapshotPlayer;
import com.malo.coach.catalog.player.PlayerPosition;
import com.malo.coach.catalog.player.PlayerPosition.Family;
import com.malo.coach.club.FormationCode;
import com.malo.coach.club.LineupFormation;
import com.malo.coach.club.PositionRatingCalculator;
import com.malo.coach.club.TeamStrengthCalculator;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class CareerOpponentLineupService {

    private static final FormationCode FORMATION = FormationCode.F433;
    private static final List<PlayerPosition> POSITIONS = LineupFormation.positionsFor(FORMATION).stream()
            .map(PlayerPosition::valueOf).toList();
    private static final int BENCH_SIZE = 11;

    public Lineup select(List<SnapshotPlayer> roster) {
        var players = roster.stream().sorted(Comparator.comparingLong(SnapshotPlayer::snapshotPlayerId)).toList();
        Set<Long> identities = new HashSet<>();
        for (var player : players) {
            if (player.snapshotPlayerId() <= 0 || !identities.add(player.snapshotPlayerId())) {
                throw new IllegalArgumentException("Les identifiants des joueurs du snapshot doivent être valides et distincts.");
            }
        }

        int[] assignment = bestAssignment(players);
        var inputs = new ArrayList<TeamStrengthCalculator.Starter>();
        Set<Long> starterIds = new HashSet<>();
        for (int slot = 0; slot < POSITIONS.size(); slot++) {
            var player = players.get(assignment[slot]);
            starterIds.add(player.snapshotPlayerId());
            inputs.add(new TeamStrengthCalculator.Starter(slot, player.snapshotPlayerId(),
                    player.naturalPosition(), player.overallRating()));
        }
        var strength = TeamStrengthCalculator.calculate(FORMATION, inputs);
        var starters = strength.players().stream().map(rating -> new Starter(players.get(assignment[rating.slotIndex()]),
                rating.slotIndex(), rating.assignedPosition(), rating.effectiveRating())).toList();
        var bench = selectBench(players.stream().filter(player -> !starterIds.contains(player.snapshotPlayerId())).toList());
        double averageOriginalRating = strength.players().stream().mapToInt(TeamStrengthCalculator.PlayerRating::baseRating)
                .average().orElseThrow();
        return new Lineup(FORMATION, starters, bench, averageOriginalRating, strength.averageRating());
    }

    private static int[] bestAssignment(List<SnapshotPlayer> players) {
        int[] scores = new int[1 << POSITIONS.size()];
        Arrays.fill(scores, -1);
        scores[0] = 0;
        int[][] assignments = new int[scores.length][POSITIONS.size()];
        for (int playerIndex = 0; playerIndex < players.size(); playerIndex++) {
            int[] weights = placementWeights(players.get(playerIndex));
            // Le masque représente les postes déjà occupés. L'ordre décroissant empêche
            // de réutiliser le joueur courant dans un état qu'il vient de créer.
            for (int mask = scores.length - 2; mask >= 0; mask--) {
                if (scores[mask] >= 0) {
                    extendAssignment(playerIndex, weights, mask, scores, assignments);
                }
            }
        }
        if (scores[scores.length - 1] < 0) {
            throw new IllegalArgumentException("L'effectif adverse doit comprendre un gardien et dix joueurs de champ.");
        }
        return assignments[scores.length - 1];
    }

    private static int[] placementWeights(SnapshotPlayer player) {
        var natural = PlayerPosition.valueOf(player.naturalPosition());
        int[] weights = new int[POSITIONS.size()];
        for (int slot = 0; slot < POSITIONS.size(); slot++) {
            var assigned = POSITIONS.get(slot);
            if ((natural == PlayerPosition.G) != (assigned == PlayerPosition.G)) {
                weights[slot] = -1;
                continue;
            }
            int effective = PositionRatingCalculator.effectiveRating(player.overallRating(), natural.name(), assigned.name());
            // Un point effectif vaut davantage que tous les départages de poste cumulés.
            int compatible = natural.ratingPosition() == assigned.ratingPosition() ? 1 : 0;
            weights[slot] = effective * (POSITIONS.size() + 1) + compatible;
        }
        return weights;
    }

    private static void extendAssignment(int playerIndex, int[] weights, int mask, int[] scores, int[][] assignments) {
        for (int slot = 0; slot < weights.length; slot++) {
            int bit = 1 << slot;
            if ((mask & bit) != 0 || weights[slot] < 0) {
                continue;
            }
            int next = mask | bit;
            int score = scores[mask] + weights[slot];
            if (score > scores[next] || (score == scores[next]
                    && precedes(assignments[mask], playerIndex, slot, next, assignments[next]))) {
                scores[next] = score;
                System.arraycopy(assignments[mask], 0, assignments[next], 0, weights.length);
                assignments[next][slot] = playerIndex;
            }
        }
    }

    private static boolean precedes(int[] previous, int playerIndex, int newSlot, int mask, int[] current) {
        // Les indices suivent l'ordre des identifiants du snapshot. Comparer les
        // postes dans l'ordre de la formation rend le résultat indépendant de l'entrée.
        for (int slot = 0; slot < current.length; slot++) {
            if ((mask & (1 << slot)) != 0) {
                int candidate = slot == newSlot ? playerIndex : previous[slot];
                if (candidate != current[slot]) {
                    return candidate < current[slot];
                }
            }
        }
        return false;
    }

    private static List<SnapshotPlayer> selectBench(List<SnapshotPlayer> reserves) {
        var ranked = reserves.stream().sorted(Comparator.comparingInt(SnapshotPlayer::overallRating).reversed()
                .thenComparingLong(SnapshotPlayer::snapshotPlayerId)).toList();
        var bench = new ArrayList<SnapshotPlayer>();
        for (var family : List.of(Family.GOALKEEPER, Family.DEFENDER, Family.MIDFIELDER, Family.FORWARD)) {
            ranked.stream().filter(player -> familyOf(player) == family).findFirst().ifPresent(bench::add);
        }
        bench.addAll(ranked.stream().filter(player -> familyOf(player) != Family.GOALKEEPER && !bench.contains(player))
                .limit(BENCH_SIZE - bench.size()).toList());
        bench.addAll(ranked.stream().filter(player -> familyOf(player) == Family.GOALKEEPER && !bench.contains(player))
                .limit(BENCH_SIZE - bench.size()).toList());
        return bench;
    }

    private static Family familyOf(SnapshotPlayer player) {
        return PlayerPosition.valueOf(player.naturalPosition()).family();
    }

    public record Starter(SnapshotPlayer player, int slotIndex, String assignedPosition, int effectiveRating) {
    }

    public record Lineup(FormationCode formation, List<Starter> starters, List<SnapshotPlayer> substitutes,
                         double averageOriginalRating, double effectiveStrength) {
        public Lineup {
            starters = List.copyOf(starters);
            substitutes = List.copyOf(substitutes);
        }
    }
}
