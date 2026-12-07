package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class NationalCupPlanRepository {
    private final JdbcTemplate jdbc;

    NationalCupPlanRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void save(long season, long competition, NationalCupDraw.FullDraw draw, List<LocalDate> dates) {
        jdbc.update("UPDATE career_competitions SET national_cup_team_count = ? WHERE id = ?",
                draw.format().teams(), competition);
        for (int index = 0; index < dates.size(); index++) {
            jdbc.update("""
                    INSERT INTO career_national_cup_dates (competition_id, team_count, round_no, scheduled_on)
                    VALUES (?, ?, ?, ?)
                    """, competition, draw.format().teams(), index + 1, dates.get(index));
        }
        List<Object[]> rows = new java.util.ArrayList<>();
        for (var seed : draw.seeds()) {
            rows.add(new Object[]{season, competition, rows.size() + 1, seed.teamId(), seed.preliminarySlot()});
        }
        jdbc.batchUpdate("""
                INSERT INTO career_national_cup_seeds (season_id, competition_id, seed_slot, team_id, preliminary_slot)
                VALUES (?, ?, ?, ?, ?)
                """, rows);
    }

    List<Long> participants(long season) {
        return jdbc.queryForList("""
                SELECT f.home_team_id FROM career_fixtures f JOIN career_competitions c ON c.id = f.competition_id
                WHERE f.season_id = ? AND c.code = 'PILOT_LEAGUE'
                UNION
                SELECT f.away_team_id FROM career_fixtures f JOIN career_competitions c ON c.id = f.competition_id
                WHERE f.season_id = ? AND c.code = 'PILOT_LEAGUE'
                """, Long.class, season, season);
    }

    List<LocalDate> datesForSeason(long season, int teamCount) {
        return jdbc.queryForList("""
                SELECT d.scheduled_on
                FROM career_national_cup_dates d JOIN career_competitions c ON c.id = d.competition_id
                WHERE c.season_id = ? AND d.team_count = ? ORDER BY d.round_no
                """, LocalDate.class, season, teamCount);
    }

    boolean hasFullCup(long season) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM career_competitions WHERE season_id = ?
                    AND code = 'NATIONAL_CUP' AND national_cup_team_count IS NOT NULL)
                """, Boolean.class, season));
    }

    int teamCount(long competition) {
        return jdbc.queryForObject("""
                SELECT COALESCE(national_cup_team_count, 8) FROM career_competitions WHERE id = ?
                """, Integer.class, competition);
    }

    LocalDate date(long competition, int round) {
        return jdbc.queryForObject("""
                SELECT scheduled_on FROM career_national_cup_dates WHERE competition_id = ? AND round_no = ?
                """, LocalDate.class, competition, round);
    }

    List<NationalCupDraw.Seed> seeds(long competition) {
        return jdbc.query("""
                SELECT team_id, preliminary_slot FROM career_national_cup_seeds
                WHERE competition_id = ? ORDER BY seed_slot
                """, (row, index) -> new NationalCupDraw.Seed(row.getObject("team_id", Long.class),
                row.getObject("preliminary_slot", Integer.class)), competition);
    }

    void insertFixture(long season, long competition, NationalCupFormat format, int round, int slot,
            LocalDate date, long home, long away) {
        jdbc.update("""
                INSERT INTO career_fixtures (season_id, competition_id, full_cup_team_count, round_no, cup_slot,
                    scheduled_on, home_team_id, away_team_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, season, competition, format.teams(), round, slot, date, home, away);
    }
}
