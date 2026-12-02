package com.malo.coach.calendar;

import com.malo.coach.club.Club;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class CareerEconomyService {
    private final JdbcTemplate jdbc;

    CareerEconomyService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Called within official match settlement, with the managed club already locked.
    void afterMatch(Club club, OfficialCareerResult result) {
        var competition = EconomyCompetition.valueOf(result.competitionCode());
        long matchIncome = competition.matchIncome(result.outcome());
        if (matchIncome > 0) {
            record(club, "MATCH_WIN", result.fixtureId(), matchIncome);
        }
        if (result.wonTitle()) {
            record(club, "COMPETITION_TITLE", result.competitionId(), competition.titlePrize());
        }
    }

    private void record(Club club, String sourceType, long sourceId, long amount) {
        int inserted = jdbc.update("""
                INSERT INTO club_economy_transactions (club_id, source_type, source_id, amount)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (club_id, source_type, source_id) DO NOTHING
                """, club.getId(), sourceType, sourceId, amount);
        if (inserted == 1) {
            club.applyBalanceChange(amount);
        }
    }
}
