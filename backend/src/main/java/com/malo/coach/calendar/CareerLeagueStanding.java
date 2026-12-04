package com.malo.coach.calendar;

public record CareerLeagueStanding(
        int position,
        long teamId,
        String teamName,
        boolean playerControlled,
        int played,
        int wins,
        int draws,
        int losses,
        int goalsFor,
        int goalsAgainst,
        int goalDifference,
        int points,
        Long clubLogoId) {
}