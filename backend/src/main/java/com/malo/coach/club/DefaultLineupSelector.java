
package com.malo.coach.club;

import com.malo.coach.catalog.player.PlayerPosition;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public final class DefaultLineupSelector {

    private DefaultLineupSelector() {
    }

    public static Selection select(List<SquadPlayerResponse> squad) {

        return select(squad, FormationCode.F433);
    }

    public static Selection select(List<SquadPlayerResponse> squad, FormationCode formation) {
        var positions = LineupFormation.positionsFor(formation);
        var available = new ArrayList<>(squad);
        var starters = new ArrayList<SquadPlayerResponse>();

        // Premier passage : rechercher un joueur à chaque poste.
        for (String position : positions) {
            starters.add(takeFirst(
                    available,
                    player -> position.equals(player.position())));
        }

        // Réserver les joueurs sans malus avant les remplacements par famille.
        for (int i = 0; i < starters.size(); i++) {
            if (starters.get(i) == null) {
                var wanted = PlayerPosition.valueOf(positions.get(i)).ratingPosition();
                starters.set(i, takeFirst(available,
                        player -> PlayerPosition.valueOf(player.position()).ratingPosition() == wanted));
            }
        }

        for (int i = 0; i < starters.size(); i++) {
            if (starters.get(i) != null) {
                continue;
            }

            var role = PlayerPosition.valueOf(positions.get(i)).family();

            var replacement = takeFirst(
                    available,
                    player -> PlayerPosition.valueOf(player.position()).family() == role);

            if (replacement == null && role != PlayerPosition.Family.GOALKEEPER) {
                replacement = takeFirst(
                        available,
                        player -> PlayerPosition.valueOf(player.position()).family() != PlayerPosition.Family.GOALKEEPER);
            }

            if (replacement == null) {
                throw new IllegalStateException(
                        "L'effectif ne permet pas d'aligner 11 joueurs dont un gardien.");
            }

            starters.set(i, replacement);
        }

        return new Selection(starters, available);
    }

    private static SquadPlayerResponse takeFirst(
            List<SquadPlayerResponse> players,
            Predicate<SquadPlayerResponse> matches) {

        for (int i = 0; i < players.size(); i++) {
            if (matches.test(players.get(i))) {
                return players.remove(i);
            }
        }

        return null;
    }

    public record Selection(
            List<SquadPlayerResponse> starters,
            List<SquadPlayerResponse> substitutes) {

        public Selection {
            starters = List.copyOf(starters);
            substitutes = List.copyOf(substitutes);
        }
    }
}
