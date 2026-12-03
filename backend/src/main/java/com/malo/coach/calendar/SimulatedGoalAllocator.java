
package com.malo.coach.calendar;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.random.RandomGenerator;

final class SimulatedGoalAllocator {

    Map<Long, Integer> allocate(
            List<Candidate> starters,
            int goals,
            RandomGenerator random) {

        Objects.requireNonNull(starters);
        Objects.requireNonNull(random);

        if (goals < 0 || starters.isEmpty()) {
            throw new IllegalArgumentException(
                    "Nombre de buts ou composition invalide.");
        }

        var ids = new HashSet<Long>();

        for (Candidate candidate : starters) {
            if (!ids.add(candidate.playerId())) {
                throw new IllegalArgumentException(
                        "Un titulaire apparaît plusieurs fois.");
            }
        }

        int totalWeight = starters.stream()
                .mapToInt(this::weight)
                .sum();

        if (totalWeight <= 0) {
            throw new IllegalArgumentException(
                    "Aucun buteur potentiel dans la composition.");
        }

        Map<Long, Integer> result = new HashMap<>();

        for (int goal = 0; goal < goals; goal++) {

            int draw = random.nextInt(totalWeight);

            for (Candidate candidate : starters) {
                draw -= weight(candidate);
                if (draw < 0) {
                    result.merge(
                            candidate.playerId(),
                            1,
                            Integer::sum);
                    break;
                }
            }
        }

        return Map.copyOf(result);
    }

    private int weight(Candidate candidate) {

        int positionWeight = switch (candidate.position()) {
            case "BU" -> 6;
            case "AG", "AD" -> 5;
            case "MOC" -> 4;
            case "MG", "MC", "MD" -> 3;
            case "MDC" -> 2;
            case "DC", "DG", "DD" -> 1;
            case "G" -> 0;
            default -> throw new IllegalArgumentException(
                    "Poste inconnu : " + candidate.position());
        };

        // La note individuelle influence la probabilité
        // d'être désigné comme buteur.
        int ratingFactor = candidate.overallRating() + 20;

        return positionWeight * ratingFactor * ratingFactor;
    }

    record Candidate(
            long playerId,
            String position,
            int overallRating) {

        Candidate {
            if (playerId <= 0) {
                throw new IllegalArgumentException(
                        "Identifiant de joueur invalide.");
            }

            Objects.requireNonNull(
                    position,
                    "Le poste est obligatoire.");

            if (overallRating < 0 || overallRating > 100) {
                throw new IllegalArgumentException(
                        "La note doit être comprise entre 0 et 100.");
            }
        }
    }

}
