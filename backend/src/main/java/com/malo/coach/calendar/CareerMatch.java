package com.malo.coach.calendar;

import com.fasterxml.jackson.annotation.JsonIgnore;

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
        boolean playerAtAway,
        @JsonIgnore Boolean fullNationalCup) {

    public CareerMatch {
        fullNationalCup = Boolean.TRUE.equals(fullNationalCup);
    }

    public CareerMatch(long matchId, String competitionCode, String competitionName, int round,
            LocalDate scheduledOn, String homeTeam, String awayTeam, boolean playerAtHome,
            Integer homeGoals, Integer awayGoals, Integer homePenalties, Integer awayPenalties) {
        this(matchId, competitionCode, competitionName, round, scheduledOn, homeTeam, awayTeam,
                playerAtHome, homeGoals, awayGoals, homePenalties, awayPenalties, null, null, !playerAtHome, false);
    }

    public CareerMatch(long matchId, String competitionCode, String competitionName, int round,
            LocalDate scheduledOn, String homeTeam, String awayTeam, boolean playerAtHome,
            Integer homeGoals, Integer awayGoals, Integer homePenalties, Integer awayPenalties,
            Long homeClubLogoId, Long awayClubLogoId, boolean playerAtAway) {
        this(matchId, competitionCode, competitionName, round, scheduledOn, homeTeam, awayTeam,
                playerAtHome, homeGoals, awayGoals, homePenalties, awayPenalties, homeClubLogoId, awayClubLogoId,
                playerAtAway, false);
    }

    @JsonIgnore
    public boolean isNationalCupFinal() {
        return "NATIONAL_CUP".equals(competitionCode) && round == NationalCupFormat.finalRound(fullNationalCup);
    }

    @JsonIgnore
    public boolean isNationalCupSemiFinal() {
        return "NATIONAL_CUP".equals(competitionCode) && round == NationalCupFormat.finalRound(fullNationalCup) - 1;
    }

    CareerMatch withOpponentLogo(Long opponentLogo) {
        return new CareerMatch(matchId, competitionCode, competitionName, round, scheduledOn, homeTeam,
                awayTeam, playerAtHome, homeGoals, awayGoals, homePenalties, awayPenalties,
                playerAtHome ? null : opponentLogo, playerAtHome ? opponentLogo : null, !playerAtHome, fullNationalCup);
    }
}
