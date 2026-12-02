
package com.malo.coach.calendar;

import java.util.List;
import java.util.OptionalInt;

public final class PilotOpponentCatalog {

    private PilotOpponentCatalog() {
    }

    // Adversaires et niveaux du championnat pilote.
    private static final List<Opponent> OPPONENTS = List.of(
            new Opponent("FC Montferrand", 74),
            new Opponent("AS Lormont", 69),
            new Opponent("Stade Belval", 83),
            new Opponent("AC Rivière", 80),
            new Opponent("FC Valmont", 86),
            new Opponent("US Port-Saint", 72),
            new Opponent("Union Nord", 77)
    );

    // Récupérer tous les adversaires.
    public static List<Opponent> all() {
        return OPPONENTS;
    }

    // Récupérer uniquement les noms des clubs.
    public static List<String> names() {
        return OPPONENTS.stream()
                .map(Opponent::name)
                .toList();
    }

    // Retrouver le niveau d'un adversaire.
    public static int ratingFor(String teamName) {
        return findRating(teamName).orElseThrow(() ->
                new IllegalArgumentException("Adversaire pilote inconnu : " + teamName));
    }

    static OptionalInt findRating(String teamName) {
        return OPPONENTS.stream()
                .filter(opponent ->
                        opponent.name().equals(teamName))
                .mapToInt(Opponent::rating)
                .findFirst();
    }

    public record Opponent(
            String name,
            int rating) {

        public Opponent {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException(
                        "Le nom de l'adversaire est obligatoire.");
            }

            if (rating < 0 || rating > 100) {
                throw new IllegalArgumentException(
                        "Le niveau doit être compris entre 0 et 100.");
            }
        }
    }
}
