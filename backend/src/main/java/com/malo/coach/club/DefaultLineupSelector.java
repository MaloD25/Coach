
package com.malo.coach.club;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public final class DefaultLineupSelector {

    private DefaultLineupSelector() {
    }

    public static Selection select(List<SquadPlayerResponse> squad) {

        var available = new ArrayList<>(squad);
        var starters = new ArrayList<SquadPlayerResponse>();

        // Premier passage : rechercher un joueur à chaque poste.
        for (String position : LineupFormation.POSITIONS) {
            starters.add(takeFirst(
                    available,
                    player -> position.equals(player.position())));
        }

        // Deuxième passage : compléter les emplacements vacants.
        for (int i = 0; i < starters.size(); i++) {
            if (starters.get(i) != null) {
                continue;
            }

            Role role = roleOf(LineupFormation.POSITIONS.get(i));

            var replacement = takeFirst(
                    available,
                    player -> roleOf(player.position()) == role);

            if (replacement == null && role != Role.GOALKEEPER) {
                replacement = takeFirst(
                        available,
                        player -> roleOf(player.position()) != Role.GOALKEEPER);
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

    private static Role roleOf(String position) {
        return switch (position) {
            case "G" -> Role.GOALKEEPER;
            case "DG", "DC", "DD" -> Role.DEFENDER;
            case "MDC", "MC", "MOC" -> Role.MIDFIELDER;
            case "AG", "BU", "AD" -> Role.FORWARD;
            default -> throw new IllegalArgumentException(
                    "Poste inconnu : " + position);
        };
    }

    private enum Role {
        GOALKEEPER, DEFENDER, MIDFIELDER, FORWARD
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
