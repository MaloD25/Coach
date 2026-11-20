package com.malo.coach.calendar;

/** Score du temps réglementaire à conserver pour une affiche précise. */
record CareerFixtureScore(long fixtureId, int homeGoals, int awayGoals) {

    CareerFixtureScore {
        if (fixtureId <= 0 || homeGoals < 0 || awayGoals < 0) {
            throw new IllegalArgumentException("Identifiant de match ou score invalide.");
        }
    }
}