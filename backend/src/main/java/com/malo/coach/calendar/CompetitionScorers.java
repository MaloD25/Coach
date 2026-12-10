package com.malo.coach.calendar;

import com.malo.coach.club.LogoPalette;
import java.util.List;

public record CompetitionScorers(
        long seasonId,
        String competitionCode,
        long playedMatches,
        long fullyCoveredMatches,
        boolean complete,
        List<Entry> scorers) {

    public record Entry(long position, long playerNumber, String playerName, Long catalogPlayerId,
                        long teamId, String teamName, long goals, long appearances,
                        Long clubLogoId, String customClubLogoId, LogoPalette customClubLogoPalette) {
    }
}
