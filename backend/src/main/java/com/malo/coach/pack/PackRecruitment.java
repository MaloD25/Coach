package com.malo.coach.pack;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class PackRecruitment {

    private static final int MAX_SQUAD_SIZE = 30;

    Plan plan(
            Set<Long> packPlayerIds,
            Set<Long> squadPlayerIds,
            List<Long> recruitIds,
            List<Long> departureIds) {

        requireDistinct(recruitIds, "Une recrue ne peut être sélectionnée qu'une fois.");
        requireDistinct(departureIds, "Un départ ne peut être sélectionné qu'une fois.");

        if (!packPlayerIds.containsAll(recruitIds)) {
            throw new IllegalArgumentException("Toutes les recrues doivent venir de ce pack.");
        }

        if (recruitIds.stream().anyMatch(squadPlayerIds::contains)) {
            throw new IllegalStateException("Une recrue est déjà dans ton effectif.");
        }

        if (!squadPlayerIds.containsAll(departureIds)) {
            throw new IllegalStateException("Un joueur à retirer n'est plus dans ton effectif.");
        }

        int requiredDepartures = Math.max(
                0, squadPlayerIds.size() + recruitIds.size() - MAX_SQUAD_SIZE);

        if (departureIds.size() != requiredDepartures) {
            throw new IllegalStateException(
                    "Nombre de départs requis : " + requiredDepartures);
        }

        return new Plan(
                List.copyOf(recruitIds),
                List.copyOf(departureIds),
                squadPlayerIds.size() + recruitIds.size() - departureIds.size());
    }

    private static void requireDistinct(List<Long> ids, String message) {
        if (new HashSet<>(ids).size() != ids.size()) {
            throw new IllegalArgumentException(message);
        }
    }

    record Plan(List<Long> recruitIds, List<Long> departureIds, int finalSquadSize) {
    }
}