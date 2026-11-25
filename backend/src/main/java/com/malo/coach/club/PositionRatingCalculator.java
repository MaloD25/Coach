
package com.malo.coach.club;

public final class PositionRatingCalculator {

    private PositionRatingCalculator() {
    }

    /*
     * Ordre des postes :
     * G, DG, DC, DD, MDC, MC, MOC, AG, BU, AD
     *
     * Chaque ligne correspond au poste naturel.
     * Chaque colonne correspond au poste occupé.
     *
     * Les valeurs représentent des points de malus.
     */
    private static final int[][] PENALTIES = {
        // G  DG DC DD MDC MC MOC AG BU AD

        {  0, 45,45,45,45,45,45,45,45,45 }, // G
        { 45, 0, 4, 8,10,13,22,21,30,28 }, // DG
        { 45, 4, 0, 4,14,19,25,30,32,30 }, // DC
        { 45, 8, 4, 0,10,13,22,28,30,21 }, // DD
        { 45,10,14,10, 0, 3, 9,18,20,18 }, // MDC
        { 45,13,19,13, 3, 0, 4,12,13,12 }, // MC
        { 45,22,25,22, 9, 4, 0, 8, 6, 8 }, // MOC
        { 45,21,30,28,18,12, 8, 0, 4, 1 }, // AG
        { 45,30,32,30,20,13, 6, 4, 0, 4 }, // BU
        { 45,28,30,21,18,12, 8, 1, 4, 0 }  // AD
    };

    public static int effectiveRating(
            int baseRating,
            String naturalPosition,
            String assignedPosition) {

        if (baseRating < 0 || baseRating > 100) {
            throw new IllegalArgumentException(
                    "La note doit être comprise entre 0 et 100.");
        }

        Position natural = parsePosition(naturalPosition);
        Position assigned = parsePosition(assignedPosition);

        // Le gardien reste à son emplacement réservé.
        // C'est déjà une règle du service de composition.
        if ((natural == Position.G) !=
                (assigned == Position.G)) {

            throw new IllegalArgumentException(
                    "Le gardien doit occuper le poste G.");
        }

        int penalty = PENALTIES[
                natural.ordinal()
        ][
                assigned.ordinal()
        ];

        return Math.max(0, baseRating - penalty);
    }

    private static Position parsePosition(String value) {

        if (value == null) {
            throw new IllegalArgumentException(
                    "Le poste est obligatoire.");
        }

        try {
            return Position.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "Poste inconnu : " + value,
                    exception);
        }
    }

    private enum Position {
        G, DG, DC, DD, MDC, MC, MOC, AG, BU, AD
    }
}
