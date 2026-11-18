package com.malo.coach.calendar;

import java.time.LocalDate;

public record CareerNextMatch(
        long matchId,
        String competitionCode,
        String competitionName,
        int round,
        LocalDate scheduledOn,
        String homeTeam,
        String awayTeam,
        boolean playerAtHome) {
}