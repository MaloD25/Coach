
package com.malo.coach.club;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class TeamStrengthCalculator {

    private TeamStrengthCalculator() {
    }

    public static TeamStrength calculate(
            FormationCode formation,
            List<Starter> starters) {

        // Récupérer les 11 postes de la formation choisie.
        List<String> assignedPositions =
                LineupFormation.positionsFor(
                        Objects.requireNonNull(formation));

        if (starters == null
                || starters.size() != assignedPositions.size()) {

            throw new IllegalArgumentException(
                    "La composition doit contenir exactement 11 titulaires.");
        }

        Set<Integer> usedSlots = new HashSet<>();
        Set<Long> usedPlayers = new HashSet<>();

        PlayerRating[] ratings =
                new PlayerRating[assignedPositions.size()];

        // Chaque joueur conserve son emplacement enregistré.
        for (Starter starter : starters) {

            if (starter == null
                    || starter.slotIndex() < 0
                    || starter.slotIndex() >= assignedPositions.size()
                    || starter.playerId() <= 0
                    || !usedSlots.add(starter.slotIndex())
                    || !usedPlayers.add(starter.playerId())) {

                throw new IllegalArgumentException(
                        "La composition contient des joueurs ou emplacements invalides.");
            }

            String assignedPosition =
                    assignedPositions.get(starter.slotIndex());

            // Réutiliser notre calculateur de malus.
            int effectiveRating =
                    PositionRatingCalculator.effectiveRating(
                            starter.baseRating(),
                            starter.naturalPosition(),
                            assignedPosition);

            ratings[starter.slotIndex()] = new PlayerRating(
                    starter.playerId(),
                    starter.slotIndex(),
                    starter.naturalPosition(),
                    assignedPosition,
                    starter.baseRating(),
                    effectiveRating);
        }

        // Calcul de la moyenne des 11 joueurs.
        int totalRating = 0;

        List<PlayerRating> results = new ArrayList<>();

        for (PlayerRating rating : ratings) {

            if (rating == null) {
                throw new IllegalArgumentException(
                        "La composition contient un emplacement manquant.");
            }

            totalRating += rating.effectiveRating();
            results.add(rating);
        }

        double averageRating =
                (double) totalRating / ratings.length;

        return new TeamStrength(
                averageRating,
                results);
    }

    // Données nécessaires au calcul.
    public record Starter(
            int slotIndex,
            long playerId,
            String naturalPosition,
            int baseRating) {
    }

    // Résultat individuel d'un titulaire.
    public record PlayerRating(
            long playerId,
            int slotIndex,
            String naturalPosition,
            String assignedPosition,
            int baseRating,
            int effectiveRating) {
    }

    // Résultat global de l'équipe.
    public record TeamStrength(
            double averageRating,
            List<PlayerRating> players) {

        public TeamStrength {
            players = List.copyOf(players);
        }
    }
}
