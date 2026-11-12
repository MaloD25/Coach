package com.malo.coach.catalog.player;

public enum CardTier {
    TKT,
    ROOKIE,
    TITULAIRE,
    STAR,
    GOAT;

    public static CardTier fromRating(int rating) {
        if (rating < 0 || rating > 100) {
            throw new IllegalArgumentException(
                "La note doit être comprise entre 0 et 100."
            );
        }

        if (rating <= 69) {
            return TKT;
        }

        if (rating <= 78) {
            return ROOKIE;
        }

        if (rating <= 85) {
            return TITULAIRE;
        }

        if (rating <= 91) {
            return STAR;
        }

        return GOAT;
    }
}