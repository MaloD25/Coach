package com.malo.coach.calendar;

import java.time.LocalDate;

public record CareerMatch(
        long matchId,
        String competitionCode,
        String competitionName,
        int round,
        LocalDate scheduledOn,
        String homeTeam,
        String awayTeam,
        boolean playerAtHome,
        Integer homeGoals,
        Integer awayGoals,
        Integer homePenalties,
        Integer awayPenalties,
        Long homeClubLogoId,
        Long awayClubLogoId,
        boolean playerAtAway) {

    public CareerMatch(long matchId, String competitionCode, String competitionName, int round,
            LocalDate scheduledOn, String homeTeam, String awayTeam, boolean playerAtHome,
            Integer homeGoals, Integer awayGoals, Integer homePenalties, Integer awayPenalties) {
        this(matchId, competitionCode, competitionName, round, scheduledOn, homeTeam, awayTeam,
                playerAtHome, homeGoals, awayGoals, homePenalties, awayPenalties, null, null, !playerAtHome);
    }

    CareerMatch withOpponentLogo(Long opponentLogo) {
        return new CareerMatch(matchId, competitionCode, competitionName, round, scheduledOn, homeTeam,
                awayTeam, playerAtHome, homeGoals, awayGoals, homePenalties, awayPenalties,
                playerAtHome ? null : opponentLogo, playerAtHome ? opponentLogo : null, !playerAtHome);
    }
}
