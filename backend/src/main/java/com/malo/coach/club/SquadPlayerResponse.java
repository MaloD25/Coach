package com.malo.coach.club;

import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.catalog.player.Player;
import com.malo.coach.catalog.organization.ClubLogoReference;

public record SquadPlayerResponse(
        Long id,
        String name,
        String position,
        short overallRating,
        CardTier cardTier,
        Long clubLogoId
) {
    public SquadPlayerResponse(Long id, String name, String position, short overallRating, CardTier cardTier) {
        this(id, name, position, overallRating, cardTier, null);
    }

    static SquadPlayerResponse from(Player player) {
        return new SquadPlayerResponse(
                player.getId(),
                player.getName(),
                player.getPosition(),
                player.getOverallRating(),
                player.getCardTier(),
                ClubLogoReference.from(player.getRealClub()));
    }
}
