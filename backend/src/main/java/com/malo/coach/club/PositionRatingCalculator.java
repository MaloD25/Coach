package com.malo.coach.club;

import com.malo.coach.catalog.player.PlayerPosition;

public final class PositionRatingCalculator {
    private PositionRatingCalculator() {
    }

    // Ordre : DG, DC, DD, MDC, MC, MOC, AG/MG, BU, AD/MD.
    private static final int[][] PENALTIES = {
        {  0,  3,  2,  7, 10, 13, 10, 15, 13 },
        {  3,  0,  3,  3, 10, 15, 20, 20, 20 },
        {  2,  3,  0,  7, 10, 13, 13, 15, 10 },
        {  7,  5,  7,  0,  1,  7, 10, 13, 10 },
        { 10, 10, 10,  1,  0,  1,  7, 10,  7 },
        { 13, 15, 13,  4,  1,  0,  5,  5,  5 },
        { 10, 20, 13, 10,  7,  4,  0,  3,  2 },
        { 15, 20, 15, 13, 10,  5,  3,  0,  3 },
        { 13, 20, 10, 10,  7,  5,  2,  3,  0 }
    };

    public static int effectiveRating(int baseRating, String naturalPosition, String assignedPosition) {
        if (baseRating < 0 || baseRating > 100) {
            throw new IllegalArgumentException("La note doit être comprise entre 0 et 100.");
        }
        if (!PlayerPosition.accepts(naturalPosition) || !PlayerPosition.accepts(assignedPosition)) {
            throw new IllegalArgumentException("Poste inconnu : " + naturalPosition + " / " + assignedPosition);
        }
        PlayerPosition natural = PlayerPosition.valueOf(naturalPosition);
        PlayerPosition assigned = PlayerPosition.valueOf(assignedPosition);
        if (natural == PlayerPosition.G || assigned == PlayerPosition.G) {
            if (natural != assigned) {
                throw new IllegalArgumentException("Le gardien doit occuper le poste G.");
            }
            return baseRating;
        }
        return Math.max(0, baseRating - PENALTIES[fieldIndex(natural)][fieldIndex(assigned)]);
    }

    private static int fieldIndex(PlayerPosition position) {
        return switch (position.ratingPosition()) {
            case DG -> 0;
            case DC -> 1;
            case DD -> 2;
            case MDC -> 3;
            case MC -> 4;
            case MOC -> 5;
            case AG -> 6;
            case BU -> 7;
            case AD -> 8;
            default -> throw new IllegalArgumentException("Poste de champ attendu : " + position);
        };
    }
}
