package com.malo.coach.club;

import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.catalog.player.Player;

public record SquadPlayerResponse(
        Long id,
        String name,
        String position,
        short overallRating,
        CardTier cardTier
) {
    static SquadPlayerResponse from(Player player) {
        return new SquadPlayerResponse(
                player.getId(),
                player.getName(),
                player.getPosition(),
                player.getOverallRating(),
                player.getCardTier());
    }
}