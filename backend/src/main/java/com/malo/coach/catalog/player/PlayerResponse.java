package com.malo.coach.catalog.player;

import java.util.Set;

public record PlayerResponse(
        Long id,
        String name,
        String position,
        Set<String> secondaryPositions,
        short overallRating,
        CardTier cardTier,
        String nationality,
        String realClubName,
        String leagueName,
        Short shooting,
        Short dribbling,
        Short defending,
        Short pace,
        Short passing,
        Short physical,
        Long clubLogoId
) {
}