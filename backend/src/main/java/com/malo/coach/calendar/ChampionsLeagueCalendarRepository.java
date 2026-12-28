package com.malo.coach.calendar;

import com.malo.coach.calendar.CareerOpponentRosterService.SnapshotPlayer;
import com.malo.coach.calendar.ChampionsLeagueKnockout.Match;
import com.malo.coach.calendar.ChampionsLeaguePhaseService.Team;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Repository
class ChampionsLeagueCalendarRepository {
    static final String CODE = "CHAMPIONS_LEAGUE";

    static final String EUROPA = "EUROPA_LEAGUE";

    static final String FINAL_WINNER_SQL = """
            CASE WHEN f.home_goals > f.away_goals OR
                      (f.home_goals = f.away_goals AND f.home_penalties > f.away_penalties)
                 THEN f.home_team_id
                 WHEN f.away_goals > f.home_goals OR
                      (f.home_goals = f.away_goals AND f.away_penalties > f.home_penalties)
                 THEN f.away_team_id END
            """;

    static boolean isEuropean(String code) {
        return CODE.equals(code) || EUROPA.equals(code);
    }

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    ChampionsLeagueCalendarRepository(JdbcTemplate jdbc, NamedParameterJdbcTemplate named) {
        this.jdbc = jdbc;
        this.named = named;
    }

    Optional<Long> findCompetition(long seasonId) {
        return findCompetition(seasonId, CODE);
    }

    Optional<Long> findCompetition(long seasonId, String code) {
        return jdbc.queryForList("""
                SELECT id FROM career_competitions WHERE season_id = ? AND code = ?
                """, Long.class, seasonId, code).stream().findFirst();
    }

    Optional<Long> findActiveCompetition(long seasonId, String code) {
        return jdbc.queryForList("""
                SELECT id FROM career_competitions WHERE season_id = ? AND code = ? AND calendar_enabled
                """, Long.class, seasonId, code).stream().findFirst();
    }

    boolean isEuropaLeague(long competitionId) {
        return EUROPA.equals(jdbc.queryForObject("SELECT code FROM career_competitions WHERE id = ?",
                String.class, competitionId));
    }

    Long extraLeague(long competitionId) {
        return jdbc.queryForObject("SELECT extra_league_id FROM career_competitions WHERE id = ?",
                Long.class, competitionId);
    }

    boolean wonTitle(long seasonId, long teamId, String code) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM career_fixtures f JOIN career_competitions c ON c.id = f.competition_id
                    WHERE c.code = ? AND c.calendar_enabled AND f.season_id = ? AND f.round_no = 13
                      AND f.bracket_slot = 1 AND f.home_goals IS NOT NULL
                      AND ? =
                """ + FINAL_WINNER_SQL + ")", Boolean.class, code, seasonId, teamId));
    }

    void activate(long seasonId) {
        activate(seasonId, CODE);
    }

    void activate(long seasonId, String code) {
        jdbc.update("UPDATE career_competitions SET calendar_enabled = TRUE WHERE season_id = ? AND code = ?",
                seasonId, code);
    }

    Map<Long, List<Long>> findRankings(long seasonId) {
        return jdbc.query("""
                SELECT league_id, real_club_id FROM career_european_rankings
                WHERE season_id = ? ORDER BY league_id, ranking_position
                """, rows -> {
            Map<Long, List<Long>> result = new LinkedHashMap<>();
            while (rows.next()) {
                result.computeIfAbsent(rows.getLong(1), ignored -> new ArrayList<>()).add(rows.getLong(2));
            }
            return result;
        }, seasonId);
    }

    void insertRankings(long seasonId, Map<Long, List<Long>> rankings) {
        List<Object[]> rows = new ArrayList<>();
        rankings.forEach((league, clubs) -> {
            for (int index = 0; index < clubs.size(); index++) {
                rows.add(new Object[]{seasonId, league, index + 1, clubs.get(index)});
            }
        });
        jdbc.batchUpdate("""
                INSERT INTO career_european_rankings (season_id, league_id, ranking_position, real_club_id)
                VALUES (?, ?, ?, ?)
                """, rows);
    }

    List<Team> teams(long competitionId) {
        return jdbc.query("""
                SELECT t.id, t.name, t.player_controlled, c.source, c.source_club_id
                FROM career_competition_participants p JOIN career_teams t ON t.id = p.team_id
                LEFT JOIN real_clubs c ON c.id = t.real_club_id
                WHERE p.competition_id = ? ORDER BY t.id
                """, (row, index) -> new Team(row.getLong(1), row.getString(2), row.getBoolean(3),
                com.malo.coach.catalog.organization.ClubLogoReference.from(row.getString(4), row.getString(5))),
                competitionId);
    }

    List<PlayedFixture> matches(long competitionId) {
        return jdbc.query("""
                SELECT f.id, f.round_no, f.scheduled_on, f.bracket_slot, f.home_team_id, f.away_team_id,
                    f.home_goals, f.away_goals, f.home_extra_goals, f.away_extra_goals,
                    f.home_penalties, f.away_penalties
                FROM career_fixtures f WHERE f.competition_id = ? ORDER BY f.round_no, f.id
                """, (row, index) -> new PlayedFixture(row.getLong(1), row.getInt(2),
                row.getObject(3, LocalDate.class), row.getObject(4, Integer.class), row.getLong(5), row.getLong(6),
                row.getObject(7, Integer.class), row.getObject(8, Integer.class),
                row.getObject(9, Integer.class), row.getObject(10, Integer.class),
                row.getObject(11, Integer.class), row.getObject(12, Integer.class)), competitionId);
    }

    void insertKnockoutFixture(long seasonId, long competitionId, int round, Match match) {
        jdbc.update("""
                INSERT INTO career_fixtures
                    (season_id, competition_id, round_no, scheduled_on, bracket_slot, home_team_id, away_team_id)
                SELECT ?, competition_id, round_no, scheduled_on, ?, ?, ?
                FROM career_competition_matchdays WHERE competition_id = ? AND round_no = ?
                ON CONFLICT (competition_id, round_no, bracket_slot) DO NOTHING
                """, seasonId, match.key().slot(), match.home().teamId(), match.away().teamId(), competitionId, round);
    }

    void saveScore(long matchId, EuropeanMatchRules.Result result) {
        var extra = result.extraTime();
        var penalties = result.shootout();
        int changed = jdbc.update("""
                UPDATE career_fixtures SET home_goals = ?, away_goals = ?,
                    home_extra_goals = ?, away_extra_goals = ?, home_penalties = ?, away_penalties = ?
                WHERE id = ? AND home_goals IS NULL
                """, result.homeGoals(), result.awayGoals(), extra == null ? null : extra.homeGoals(),
                extra == null ? null : extra.awayGoals(), penalties == null ? null : penalties.homeScored(),
                penalties == null ? null : penalties.awayScored(), matchId);
        if (changed != 1) throw new IllegalStateException("Le résultat européen est déjà enregistré.");
    }

    Season season(long seasonId) {
        return jdbc.queryForObject("""
                SELECT s.starts_on, c.country, player.id AS player_team_id,
                       (SELECT p.id FROM career_seasons p WHERE p.club_id = s.club_id
                        AND p.starts_on < s.starts_on ORDER BY p.starts_on DESC LIMIT 1) AS previous_id,
                       EXISTS (SELECT 1 FROM career_seasons n WHERE n.club_id = s.club_id
                               AND n.starts_on > s.starts_on) AS superseded,
                       EXISTS (SELECT 1 FROM career_fixtures f WHERE f.season_id = s.id
                               AND NOT f.foreign_fixture AND f.home_goals IS NOT NULL) AS played
                FROM career_seasons s JOIN clubs c ON c.id = s.club_id
                JOIN career_teams player ON player.season_id = s.id AND player.player_controlled
                WHERE s.id = ?
                """, (row, index) -> new Season(row.getObject("starts_on", LocalDate.class),
                row.getString("country"), row.getLong("player_team_id"), row.getObject("previous_id", Long.class),
                row.getBoolean("superseded"), row.getBoolean("played")), seasonId);
    }

    Set<LocalDate> occupiedDates(long seasonId) {
        return Set.copyOf(jdbc.queryForList("""
                SELECT scheduled_on FROM career_fixtures WHERE season_id = ? AND NOT foreign_fixture
                UNION
                SELECT d.scheduled_on FROM career_competition_matchdays d
                JOIN career_competitions c ON c.id = d.competition_id WHERE c.season_id = ?
                """, LocalDate.class, seasonId, seasonId));
    }

    Map<Long, List<SnapshotPlayer>> existingSnapshots(long careerClubId, Collection<Long> clubIds) {
        if (clubIds.isEmpty()) return Map.of();
        return named.query("""
                SELECT real_club_id, id, catalog_player_id, player_name, natural_position, overall_rating
                FROM career_opponent_players
                WHERE career_club_id = :careerClubId AND real_club_id IN (:clubIds)
                """, Map.of("careerClubId", careerClubId, "clubIds", clubIds), rows -> {
            Map<Long, List<SnapshotPlayer>> snapshots = new HashMap<>();
            while (rows.next()) {
                snapshots.computeIfAbsent(rows.getLong("real_club_id"), ignored -> new ArrayList<>())
                        .add(new SnapshotPlayer(rows.getLong("id"), rows.getLong("catalog_player_id"),
                                rows.getString("player_name"), rows.getString("natural_position"),
                                rows.getShort("overall_rating")));
            }
            return snapshots;
        });
    }

    long insertCompetition(long seasonId) {
        return insertCompetition(seasonId, CODE, "Ligue des champions", null);
    }

    long insertCompetition(long seasonId, String code, String name, Long extraLeagueId) {
        return jdbc.queryForObject("""
                INSERT INTO career_competitions (season_id, code, name, calendar_enabled, extra_league_id)
                VALUES (?, ?, ?, FALSE, ?) RETURNING id
                """, Long.class, seasonId, code, name, extraLeagueId);
    }

    void insertParticipants(long seasonId, long competitionId, List<Participant> participants) {
        jdbc.batchUpdate("""
                INSERT INTO career_competition_participants (season_id, competition_id, team_id, league_id)
                VALUES (?, ?, ?, ?)
                """, participants, participants.size(), (statement, participant) -> {
            statement.setLong(1, seasonId);
            statement.setLong(2, competitionId);
            statement.setLong(3, participant.teamId());
            statement.setLong(4, participant.leagueId());
        });
    }

    void insertMatchdays(long competitionId, List<Matchday> matchdays) {
        jdbc.batchUpdate("""
                INSERT INTO career_competition_matchdays (competition_id, round_no, phase, leg, scheduled_on)
                VALUES (?, ?, ?, ?, ?)
                """, matchdays, matchdays.size(), (statement, day) -> {
            statement.setLong(1, competitionId);
            statement.setInt(2, day.round());
            statement.setString(3, day.phase());
            statement.setInt(4, day.leg());
            statement.setObject(5, day.date());
        });
    }

    void insertLeagueFixtures(long seasonId, long competitionId, List<LeagueScheduleGenerator.Fixture> fixtures) {
        jdbc.batchUpdate("""
                INSERT INTO career_fixtures (season_id, competition_id, round_no, scheduled_on, home_team_id, away_team_id)
                SELECT ?, competition_id, round_no, scheduled_on, ?, ?
                FROM career_competition_matchdays WHERE competition_id = ? AND round_no = ?
                """, fixtures, fixtures.size(), (statement, fixture) -> {
            statement.setLong(1, seasonId);
            statement.setLong(2, fixture.homeTeamId());
            statement.setLong(3, fixture.awayTeamId());
            statement.setLong(4, competitionId);
            statement.setInt(5, fixture.round());
        });
    }

    List<Matchday> findMatchdays(long competitionId) {
        return jdbc.query("""
                SELECT round_no, phase, leg, scheduled_on FROM career_competition_matchdays
                WHERE competition_id = ? ORDER BY round_no
                """, (row, index) -> new Matchday(row.getInt(1), row.getString(2), row.getInt(3),
                row.getObject(4, LocalDate.class)), competitionId);
    }

    Plan load(long competitionId) {
        var participants = jdbc.query("""
                SELECT p.team_id, p.league_id, t.real_club_id
                FROM career_competition_participants p JOIN career_teams t ON t.id = p.team_id
                WHERE p.competition_id = ? ORDER BY p.league_id, p.team_id
                """, (row, index) -> new Participant(row.getLong(1), row.getLong(2),
                row.getObject(3, Long.class)), competitionId);
        var matchdays = findMatchdays(competitionId);
        var fixtures = jdbc.query("""
                SELECT id, round_no, home_team_id, away_team_id FROM career_fixtures
                WHERE competition_id = ? ORDER BY round_no, id
                """, (row, index) -> new Fixture(row.getLong(1), row.getInt(2),
                row.getLong(3), row.getLong(4)), competitionId);
        return new Plan(competitionId, List.copyOf(participants), List.copyOf(matchdays), List.copyOf(fixtures));
    }

    record Season(LocalDate startsOn, String country, long playerTeamId, Long previousId,
                  boolean superseded, boolean played) {
    }

    record Participant(long teamId, long leagueId, Long realClubId) {
    }

    record Matchday(int round, String phase, int leg, LocalDate date) {
    }

    record Fixture(long id, int round, long homeTeamId, long awayTeamId) {
    }

    record PlayedFixture(long id, int round, LocalDate date, Integer slot, long home, long away,
                         Integer homeGoals, Integer awayGoals, Integer homeExtra, Integer awayExtra,
                         Integer homePenalties, Integer awayPenalties) {
        boolean played() {
            return homeGoals != null;
        }
    }

    record Plan(long competitionId, List<Participant> participants, List<Matchday> matchdays, List<Fixture> fixtures) {
    }
}
