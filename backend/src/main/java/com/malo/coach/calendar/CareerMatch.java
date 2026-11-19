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
        Integer awayPenalties) {
}