package com.malo.coach.catalog.player;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.malo.coach.catalog.player.CardTier;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CardTierTests {

    @ParameterizedTest
    @CsvSource({
        "0, TKT",
        "69, TKT",
        "70, ROOKIE",
        "78, ROOKIE",
        "79, TITULAIRE",
        "85, TITULAIRE",
        "86, STAR",
        "91, STAR",
        "92, GOAT",
        "100, GOAT"
    })
    void shouldDetermineTierFromRating(int rating, CardTier expectedTier) {
        assertEquals(expectedTier, CardTier.fromRating(rating));
    }
}