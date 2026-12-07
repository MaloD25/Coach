
package com.malo.coach.calendar;

import com.malo.coach.catalog.organization.ClubLogoReference;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CareerSeasonReportRepository {

    private final JdbcTemplate jdbc;

    public CareerSeasonReportRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final String CUP_WINNER = """
            FROM career_fixtures f
            JOIN career_competitions c ON c.id = f.competition_id AND c.season_id = f.season_id
            JOIN career_seasons s ON s.id = f.season_id
            JOIN career_teams winner ON winner.season_id = f.season_id AND winner.id = CASE
                WHEN f.home_goals > f.away_goals
                    OR (f.home_goals = f.away_goals AND f.home_penalties > f.away_penalties)
                THEN f.home_team_id
                WHEN f.away_goals > f.home_goals
                    OR (f.home_goals = f.away_goals AND f.away_penalties > f.home_penalties)
                THEN f.away_team_id
            END
            LEFT JOIN real_clubs real ON real.id = winner.real_club_id
            WHERE c.code = 'NATIONAL_CUP' AND f.round_no = (""" + NationalCupFormat.FINAL_ROUND_SQL + """
            ) AND f.cup_slot = 1
            """;

    public Optional<CupWinner> findCupWinner(long seasonId) {
        return jdbc.query("SELECT winner.id, winner.name, winner.player_controlled, real.source, real.source_club_id " + CUP_WINNER
                + " AND s.id = ?", (row, index) -> new CupWinner(
                        row.getLong("id"), row.getString("name"), row.getBoolean("player_controlled"),
                        ClubLogoReference.from(row.getString("source"), row.getString("source_club_id"))), seasonId)
                .stream().findFirst();
    }

    Optional<LocalDate> findLatestCupTitleBefore(long clubId, LocalDate startsOn) {
        return Optional.ofNullable(jdbc.queryForObject("SELECT MAX(s.starts_on) " + CUP_WINNER
                + " AND s.club_id = ? AND s.starts_on < ? AND winner.player_controlled",
                LocalDate.class, clubId, startsOn));
    }

    public int findPlayerLastCupRound(long seasonId) {

        return jdbc.queryForObject("""
                SELECT COALESCE(MAX(f.round_no), 0)

                FROM career_fixtures f

                JOIN career_competitions c
                  ON c.id = f.competition_id
                 AND c.season_id = f.season_id

                JOIN career_teams home
                  ON home.id = f.home_team_id
                 AND home.season_id = f.season_id

                JOIN career_teams away
                  ON away.id = f.away_team_id
                 AND away.season_id = f.season_id

                WHERE f.season_id = ?
                  AND c.code = 'NATIONAL_CUP'
                  AND (
                      home.player_controlled
                      OR away.player_controlled
                  )
                """,
                Integer.class,
                seasonId);
    }

    int findCupTeamCount(long seasonId) {
        return jdbc.queryForObject("""
                SELECT COALESCE(MAX(national_cup_team_count), 8) FROM career_competitions
                WHERE season_id = ? AND code = 'NATIONAL_CUP'
                """, Integer.class, seasonId);
    }

    List<TeamCupRound> findOfficialCupRounds(long seasonId) {
        return jdbc.query("""
                SELECT side.team_id, MAX(f.round_no) AS last_round
                FROM career_fixtures f
                JOIN career_competitions c ON c.id = f.competition_id AND c.season_id = f.season_id
                CROSS JOIN LATERAL (VALUES (f.home_team_id), (f.away_team_id)) side(team_id)
                WHERE f.season_id = ? AND c.code = 'NATIONAL_CUP'
                    AND f.home_goals IS NOT NULL AND f.away_goals IS NOT NULL
                GROUP BY side.team_id
                """, (row, index) -> new TeamCupRound(row.getLong(1), row.getInt(2)), seasonId);
    }

    List<ForeignLeagueTeam> findForeignLeagueTeams(long seasonId) {
        return jdbc.query("""
                SELECT t.id, t.real_club_id, c.foreign_league_id, c.code, c.name
                FROM career_competitions c
                JOIN career_competition_participants p ON p.competition_id = c.id AND p.season_id = c.season_id
                JOIN career_teams t ON t.id = p.team_id AND t.season_id = c.season_id
                WHERE c.season_id = ? AND c.foreign_league_id IS NOT NULL AND t.real_club_id IS NOT NULL
                """, (row, index) -> new ForeignLeagueTeam(row.getLong(1), row.getLong(2),
                        row.getLong(3), row.getString(4), row.getString(5)), seasonId);
    }

    record TeamCupRound(long teamId, int round) {}

    record ForeignLeagueTeam(long teamId, long realClubId, long leagueId, String code, String name) {}

    public record CupWinner(
            long teamId,
            String teamName, boolean playerControlled, Long clubLogoId) {
        public CupWinner(long teamId, String teamName, boolean playerControlled) {
            this(teamId, teamName, playerControlled, null);
        }
    }
}
