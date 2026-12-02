package com.malo.coach.calendar;

import java.util.OptionalDouble;

import com.malo.coach.club.Club;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class CareerSupporterService {
    private final JdbcTemplate jdbc;

    CareerSupporterService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Called for a newly official fixture with the managed club already locked.
    void afterMatch(Club club, OfficialCareerResult result) {
        var competition = SupporterCompetition.valueOf(result.competitionCode());
        var pilotRating = PilotOpponentCatalog.findRating(result.opponentName());
        var rating = pilotRating.isPresent() ? OptionalDouble.of(pilotRating.getAsInt()) : OptionalDouble.empty();
        record(club, result.fixtureId(), null, competition.matchDelta(result.outcome(), rating));

        if (result.wonTitle()) {
            record(club, null, result.competitionId(), competition.trophyBonus());
        }
    }

    private void record(Club club, Long fixtureId, Long trophyCompetitionId, int delta) {
        int appliedDelta = (int) Math.max(delta, -club.getSupportersCount());
        int inserted = jdbc.update("""
                INSERT INTO club_supporter_events
                    (club_id, fixture_id, trophy_competition_id, requested_delta, applied_delta)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT DO NOTHING
                """, club.getId(), fixtureId, trophyCompetitionId, delta, appliedDelta);
        if (inserted == 1) {
            club.applySupporterChange(appliedDelta);
        }
    }
}
