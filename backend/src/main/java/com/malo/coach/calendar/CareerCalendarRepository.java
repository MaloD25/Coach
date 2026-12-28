package com.malo.coach.calendar;

import com.malo.coach.catalog.organization.ClubLogoReference;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.function.IntFunction;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class CareerCalendarRepository {

  private static final String SEASON_MATCHES_SQL = """
      SELECT f.id AS match_id,
             c.code AS competition_code,
             c.name AS competition_name,
             f.full_cup_team_count IS NOT NULL AS full_cup,
             f.round_no,
             f.scheduled_on,
             home.name AS home_team,
             away.name AS away_team,
             home.player_controlled AS player_at_home,
             away.player_controlled AS player_at_away,
             f.home_goals,
             f.away_goals,
             f.home_penalties,
             f.away_penalties,
             home_club.source AS home_source, home_club.source_club_id AS home_source_id,
             away_club.source AS away_source, away_club.source_club_id AS away_source_id
      FROM career_fixtures f
      JOIN career_competitions c
        ON c.season_id = f.season_id AND c.id = f.competition_id
      JOIN career_teams home
        ON home.season_id = f.season_id AND home.id = f.home_team_id
      JOIN career_teams away
        ON away.season_id = f.season_id AND away.id = f.away_team_id
      LEFT JOIN real_clubs home_club ON home_club.id = home.real_club_id
      LEFT JOIN real_clubs away_club ON away_club.id = away.real_club_id
      WHERE f.season_id = ? AND c.calendar_enabled
      """;
  private static final String PLAYER_MATCHES_SQL = SEASON_MATCHES_SQL
      + " AND (home.player_controlled OR away.player_controlled) ";

  private static final RowMapper<CareerMatch> MATCH_MAPPER = (row, index) -> new CareerMatch(
      row.getLong("match_id"),
      row.getString("competition_code"),
      row.getString("competition_name"),
      row.getInt("round_no"),
      row.getObject("scheduled_on", LocalDate.class),
      row.getString("home_team"),
      row.getString("away_team"),
      row.getBoolean("player_at_home"),
      row.getObject("home_goals", Integer.class),
      row.getObject("away_goals", Integer.class),
      row.getObject("home_penalties", Integer.class),
      row.getObject("away_penalties", Integer.class),
      ClubLogoReference.from(row.getString("home_source"), row.getString("home_source_id")),
      ClubLogoReference.from(row.getString("away_source"), row.getString("away_source_id")),
      row.getBoolean("player_at_away"), row.getBoolean("full_cup"));

  private final JdbcTemplate jdbc;
  private final NamedParameterJdbcTemplate inserts;

  public CareerCalendarRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
    this.inserts = new NamedParameterJdbcTemplate(jdbc);
  }

  Optional<Long> findSeasonId(long clubId, LocalDate startsOn) {
    return jdbc.query("""
        SELECT id
        FROM career_seasons
        WHERE club_id = ? AND starts_on = ?
        """, (row, index) -> row.getLong("id"), clubId, startsOn)
        .stream()
        .findFirst();
  }

  record SeasonIdentity(long id, LocalDate startsOn, SportingSeasonFormat format) {
    SeasonIdentity(long id, LocalDate startsOn) {
      this(id, startsOn, SportingSeasonFormat.LEGACY);
    }
  }

  Optional<SeasonIdentity> findLatestSeason(long clubId) {
    return jdbc.query("""
        SELECT id, starts_on, sporting_format
        FROM career_seasons
        WHERE club_id = ?
        ORDER BY starts_on DESC, id DESC
        LIMIT 1
        """,
        (row, index) -> new SeasonIdentity(
            row.getLong("id"),
            row.getObject("starts_on", LocalDate.class), SportingSeasonFormat.valueOf(row.getString("sporting_format"))),
        clubId)
        .stream()
        .findFirst();
  }

  Optional<SeasonIdentity> findSeasonForClub(
      long clubId,
      long seasonId) {

    return jdbc.query("""
        SELECT id, starts_on, sporting_format
        FROM career_seasons
        WHERE club_id = ?
          AND id = ?
        """,
        (row, index) -> new SeasonIdentity(
            row.getLong("id"),
            row.getObject("starts_on", LocalDate.class), SportingSeasonFormat.valueOf(row.getString("sporting_format"))),
        clubId,
        seasonId)
        .stream()
        .findFirst();
  }

  // L’alias season désigne la saison évaluée, y compris dans les requêtes groupées.
  private static final String SEASON_COMPLETED = """
      NOT EXISTS (
          SELECT 1 FROM career_fixtures f
          JOIN career_competitions c ON c.id = f.competition_id
          WHERE f.season_id = season.id AND c.calendar_enabled
            AND (f.home_goals IS NULL OR f.away_goals IS NULL)
      )
      AND (EXISTS (
          SELECT 1 FROM career_fixtures f
          JOIN career_competitions c ON c.id = f.competition_id AND c.season_id = f.season_id
          WHERE f.season_id = season.id AND c.code = 'NATIONAL_CUP'
            AND f.round_no = (""" + NationalCupFormat.FINAL_ROUND_SQL + """
             ) AND f.cup_slot = 1
            AND f.home_goals IS NOT NULL AND f.away_goals IS NOT NULL
      ) OR (season.sporting_format = 'LEGACY'
          AND NOT EXISTS (
              SELECT 1 FROM career_competitions c WHERE c.season_id = season.id AND c.code = 'NATIONAL_CUP'
          )
          AND 56 = (
              SELECT COUNT(*) FROM career_competitions c
              JOIN career_fixtures f ON f.competition_id = c.id
              WHERE c.season_id = season.id AND c.code = 'PILOT_LEAGUE' AND c.calendar_enabled
          )
      ))
      AND NOT EXISTS (
          SELECT 1 FROM career_competitions c
          WHERE c.season_id = season.id AND c.code IN ('CHAMPIONS_LEAGUE', 'EUROPA_LEAGUE') AND c.calendar_enabled
            AND NOT EXISTS (
                SELECT 1 FROM career_fixtures f WHERE f.competition_id = c.id
                AND f.round_no = 13 AND f.bracket_slot = 1 AND f.home_goals IS NOT NULL
            )
      )
      AND (season.sporting_format = 'LEGACY' OR (
          SELECT COUNT(*) FROM career_competitions c
          WHERE c.season_id = season.id AND c.calendar_enabled
            AND c.code IN ('PILOT_LEAGUE', 'NATIONAL_CUP')
      ) = 2 AND NOT EXISTS (
          SELECT 1 FROM career_competitions c
          WHERE c.season_id = season.id AND c.calendar_enabled
            AND c.code IN ('PILOT_LEAGUE', 'NATIONAL_CUP', 'CHAMPIONS_LEAGUE', 'EUROPA_LEAGUE')
            AND (SELECT COUNT(*) FROM career_fixtures f WHERE f.competition_id = c.id) <>
                CASE c.code
                    WHEN 'PILOT_LEAGUE' THEN CASE season.sporting_format WHEN 'FULL_18' THEN 306 ELSE 380 END
                    WHEN 'NATIONAL_CUP' THEN CASE season.sporting_format WHEN 'FULL_18' THEN 17 ELSE 19 END
                    WHEN 'CHAMPIONS_LEAGUE' THEN 101
                    WHEN 'EUROPA_LEAGUE' THEN 29
                END
      ))
      """;

  public boolean isSeasonCompleted(long seasonId) {
    return Boolean.TRUE.equals(jdbc.queryForObject("""
        SELECT EXISTS (
          SELECT 1 FROM career_seasons season
          WHERE season.id = ? AND
        """ + SEASON_COMPLETED + ")", Boolean.class, seasonId));
  }

  boolean isCompetitionCompleted(long competitionId) {
    return Boolean.TRUE.equals(jdbc.queryForObject("""
        SELECT COALESCE(BOOL_AND(home_goals IS NOT NULL AND away_goals IS NOT NULL), false)
        FROM career_fixtures
        WHERE competition_id = ?
        """, Boolean.class, competitionId));
  }

  public LocalDate findSeasonStart(long clubId, long seasonId) {
    return findSeasonForClub(clubId, seasonId).orElseThrow().startsOn();
  }

  public LocalDate findSeasonLastPlayedDate(long seasonId) {
    return jdbc.queryForObject("""
        SELECT MAX(scheduled_on)
        FROM career_fixtures
        WHERE season_id = ? AND NOT foreign_fixture AND home_goals IS NOT NULL AND away_goals IS NOT NULL
        """, LocalDate.class, seasonId);
  }

  public boolean isLatestCompletedPlayerMatch(long clubId, LocalDate date, long fixtureId) {
    return !Boolean.TRUE.equals(jdbc.queryForObject("""
        SELECT EXISTS (
          SELECT 1 FROM career_seasons s
          JOIN career_teams t ON t.season_id = s.id AND t.player_controlled
          JOIN career_fixtures f ON f.season_id = s.id AND t.id IN (f.home_team_id, f.away_team_id)
          WHERE s.club_id = ? AND f.home_goals IS NOT NULL AND f.away_goals IS NOT NULL
            AND (f.scheduled_on, f.id) > (?, ?)
        )
        """, Boolean.class, clubId, date, fixtureId));
  }

  public LocalDate findRecruitmentDate(long clubId) {
    return findLatestSeason(clubId).map(season -> jdbc.queryForObject("""
        SELECT COALESCE(MAX(f.scheduled_on), s.starts_on)
        FROM career_seasons s
        LEFT JOIN career_fixtures f ON f.season_id = s.id
          AND NOT f.foreign_fixture AND f.home_goals IS NOT NULL AND f.away_goals IS NOT NULL
        WHERE s.id = ?
        GROUP BY s.starts_on
        """, LocalDate.class, season.id())).orElse(CareerSeasonService.PILOT_START);
  }

  public Optional<CareerMatch> findFirstPlayerMatch(long seasonId) {
    return jdbc.query(PLAYER_MATCHES_SQL + """
          AND f.home_goals IS NULL
        ORDER BY f.scheduled_on, f.id
        LIMIT 1
        """, MATCH_MAPPER, seasonId)
        .stream()
        .findFirst();
  }

  public Optional<CareerMatch> findCompletedPlayerMatch(
      long clubId,
      long seasonId,
      long matchId) {

    return jdbc.query(
        PLAYER_MATCHES_SQL + """
            AND f.id = ?
            AND f.home_goals IS NOT NULL
            AND f.away_goals IS NOT NULL
            AND EXISTS (
                SELECT 1
                FROM career_seasons s
                WHERE s.id = f.season_id
                  AND s.club_id = ?
            )
            """,
        MATCH_MAPPER,
        seasonId,
        matchId,
        clubId)
        .stream()
        .findFirst();
  }

  List<CareerMatch> findPlayerMatchesInMonth(long seasonId, YearMonth month) {
    return jdbc.query(PLAYER_MATCHES_SQL + """
          AND f.scheduled_on >= ?
          AND f.scheduled_on < ?
        ORDER BY f.scheduled_on, f.id
        """, MATCH_MAPPER,
        seasonId,
        month.atDay(1),
        month.plusMonths(1).atDay(1));
  }

  List<CareerMatch> findLeagueMatches(long seasonId) {
    return jdbc.query(SEASON_MATCHES_SQL + """
        AND c.code = 'PILOT_LEAGUE'
        ORDER BY f.round_no, f.id
        """, MATCH_MAPPER, seasonId);
  }

  List<CareerMatch> findNationalCupMatches(long seasonId) {
    return jdbc.query(SEASON_MATCHES_SQL + """
        AND c.code = 'NATIONAL_CUP' AND f.cup_slot IS NOT NULL
        ORDER BY f.round_no, f.cup_slot
        """, MATCH_MAPPER, seasonId);
  }

  record PlayableFixture(
      long seasonId,
      long competitionId,
      String competitionCode,
      int round,
      boolean playerAtHome,
      String opponentName,
      Integer homeGoals,
      Integer awayGoals,
      Integer homePenalties,
      Integer awayPenalties,
      long careerClubId,
      long opponentTeamId,
      boolean realOpponent,
      Long opponentClubLogoId,
      boolean fullNationalCup,
      SportingSeasonFormat sportingFormat) {
  }

  Optional<String> findLiveProgressJson(long matchId) {
    return jdbc.query("""
        SELECT progress::text FROM career_live_match_sessions
        WHERE fixture_id = ? AND progress IS NOT NULL
        """, (row, index) -> row.getString(1), matchId).stream().findFirst();
  }

  Optional<PlayableFixture> findPlayablePlayerFixture(long clubId, long matchId) {
    return jdbc.query("""
        SELECT f.season_id, f.competition_id, c.code AS competition_code,
               f.round_no, f.home_team_id = player.id AS player_at_home,
               opponent.name AS opponent_name, f.home_goals, f.away_goals,
               f.full_cup_team_count IS NOT NULL AS full_cup, s.sporting_format,
               f.home_penalties, f.away_penalties, s.club_id, opponent.id AS opponent_id,
               opponent.real_club_id IS NOT NULL AS real_opponent,
               real.source AS opponent_source, real.source_club_id AS opponent_source_id
        FROM career_fixtures f
        JOIN career_seasons s ON s.id = f.season_id
        JOIN career_competitions c
          ON c.season_id = f.season_id AND c.id = f.competition_id
        JOIN career_teams player
          ON player.season_id = f.season_id
         AND player.player_controlled
         AND (player.id = f.home_team_id OR player.id = f.away_team_id)
        JOIN career_teams opponent
          ON opponent.season_id = f.season_id
         AND opponent.id = CASE WHEN f.home_team_id = player.id THEN f.away_team_id ELSE f.home_team_id END
        LEFT JOIN real_clubs real ON real.id = opponent.real_club_id
        WHERE s.club_id = ?
          AND f.id = ?
          AND c.calendar_enabled
          AND (
              (c.code = 'PILOT_LEAGUE' AND f.cup_slot IS NULL)
              OR (c.code = 'NATIONAL_CUP' AND f.cup_slot IS NOT NULL)
              OR c.code IN ('CHAMPIONS_LEAGUE', 'EUROPA_LEAGUE')
          )
        """, (row, index) -> new PlayableFixture(
        row.getLong("season_id"),
        row.getLong("competition_id"),
        row.getString("competition_code"),
        row.getInt("round_no"),
        row.getBoolean("player_at_home"),
        row.getString("opponent_name"),
        row.getObject("home_goals", Integer.class),
        row.getObject("away_goals", Integer.class),
        row.getObject("home_penalties", Integer.class),
        row.getObject("away_penalties", Integer.class),
        row.getLong("club_id"), row.getLong("opponent_id"), row.getBoolean("real_opponent"),
        ClubLogoReference.from(row.getString("opponent_source"), row.getString("opponent_source_id")),
        row.getBoolean("full_cup"), SportingSeasonFormat.valueOf(row.getString("sporting_format"))),
        clubId, matchId)
        .stream()
        .findFirst();
  }

  List<Long> findRoundFixtureIds(long seasonId, long competitionId, int round) {
    return jdbc.queryForList("""
        SELECT id
        FROM career_fixtures
        WHERE season_id = ? AND competition_id = ? AND round_no = ?
        ORDER BY id
        """, Long.class, seasonId, competitionId, round);
  }

  List<Long> findLeagueParticipantIds(long seasonId, long competitionId) {
    return jdbc.queryForList("""
        SELECT home_team_id AS team_id FROM career_fixtures
        WHERE season_id = ? AND competition_id = ? AND cup_slot IS NULL
        UNION
        SELECT away_team_id AS team_id FROM career_fixtures
        WHERE season_id = ? AND competition_id = ? AND cup_slot IS NULL
        """, Long.class, seasonId, competitionId, seasonId, competitionId);
  }

  record RoundMatch(
      long fixtureId,
      String homeTeam,
      String awayTeam,
      boolean homePlayerControlled,
      boolean awayPlayerControlled,
      long homeTeamId,
      long awayTeamId,
      boolean homeRealOpponent,
      boolean awayRealOpponent,
      boolean official) {
  }

  List<RoundMatch> findRoundMatches(
      long seasonId,
      long competitionId,
      int round) {

    return jdbc.query("""
        SELECT
            f.id AS fixture_id,
            home.name AS home_team,
            away.name AS away_team,
            home.player_controlled AS home_player,
            away.player_controlled AS away_player,
            home.id AS home_id, away.id AS away_id,
            home.real_club_id IS NOT NULL AS home_real, away.real_club_id IS NOT NULL AS away_real,
            f.home_goals IS NOT NULL OR f.away_goals IS NOT NULL AS official
        FROM career_fixtures f
        JOIN career_teams home
          ON home.id = f.home_team_id
         AND home.season_id = f.season_id
        JOIN career_teams away
          ON away.id = f.away_team_id
         AND away.season_id = f.season_id
        WHERE f.season_id = ?
          AND f.competition_id = ?
          AND f.round_no = ?
          AND f.cup_slot IS NULL
        ORDER BY f.id
        """,
        (row, index) -> new RoundMatch(
            row.getLong("fixture_id"),
            row.getString("home_team"),
            row.getString("away_team"),
            row.getBoolean("home_player"),
            row.getBoolean("away_player"),
            row.getLong("home_id"), row.getLong("away_id"),
            row.getBoolean("home_real"), row.getBoolean("away_real"), row.getBoolean("official")),
        seasonId,
        competitionId,
        round);
  }

  int saveFixtureScore(long fixtureId, int homeGoals, int awayGoals) {
    return jdbc.update("""
        UPDATE career_fixtures
        SET home_goals = ?, away_goals = ?
        WHERE id = ?
          AND cup_slot IS NULL
          AND home_goals IS NULL
          AND away_goals IS NULL
        """, homeGoals, awayGoals, fixtureId);
  }

  private static final String UNPLAYED_CUP_FIXTURE = """
        FROM career_competitions AS c
        WHERE f.id = ?
          AND c.id = f.competition_id
          AND c.season_id = f.season_id
          AND c.code = 'NATIONAL_CUP'
          AND f.cup_slot IS NOT NULL
          AND f.home_goals IS NULL
          AND f.away_goals IS NULL
        """;

  int saveNationalCupScore(long fixtureId, NationalCupMatchResolver.Result result) {
    var shootout = result.shootout();
    return jdbc.update("""
        UPDATE career_fixtures AS f
        SET home_goals = ?, away_goals = ?, home_penalties = ?, away_penalties = ?
        """ + UNPLAYED_CUP_FIXTURE, result.homeGoals(), result.awayGoals(),
        shootout == null ? null : shootout.homeScored(), shootout == null ? null : shootout.awayScored(), fixtureId);
  }

  int saveNationalCupScore(long fixtureId, EuropeanMatchRules.Result result) {
    var shootout = result.shootout();
    var extra = result.extraTime();
    return jdbc.update("""
        UPDATE career_fixtures AS f
        SET home_goals = ?, away_goals = ?, home_penalties = ?, away_penalties = ?,
            home_extra_goals = ?, away_extra_goals = ?
        """ + UNPLAYED_CUP_FIXTURE + " AND f.full_cup_team_count IS NOT NULL", result.homeGoals(), result.awayGoals(),
        shootout == null ? null : shootout.homeScored(), shootout == null ? null : shootout.awayScored(),
        extra == null ? null : extra.homeGoals(), extra == null ? null : extra.awayGoals(), fixtureId);
  }

  record CupFixture(
      long id,
      LocalDate scheduledOn,
      long homeTeamId,
      long awayTeamId,
      Integer homeGoals,
      String homeTeam,
      String awayTeam,
      boolean homePlayerControlled,
      boolean awayPlayerControlled,
      boolean homeRealOpponent,
      boolean awayRealOpponent) {
  }

  Optional<Long> findNationalCupSeasonId(long clubId, long competitionId) {
    return jdbc.query("""
        SELECT c.season_id
        FROM career_competitions c
        JOIN career_seasons s ON s.id = c.season_id
        WHERE s.club_id = ?
          AND c.id = ?
          AND c.code = 'NATIONAL_CUP'
        """, (row, index) -> row.getLong("season_id"), clubId, competitionId)
        .stream()
        .findFirst();
  }

  List<CupFixture> findNationalCupRound(long seasonId, long competitionId, int round) {
    return jdbc.query("""
        SELECT f.id, f.scheduled_on, f.home_team_id, f.away_team_id, f.home_goals,
               home.name AS home_team, away.name AS away_team,
               home.player_controlled AS home_player, away.player_controlled AS away_player,
               home.real_club_id IS NOT NULL AS home_real, away.real_club_id IS NOT NULL AS away_real
        FROM career_fixtures f
        JOIN career_teams home ON home.id = f.home_team_id
        JOIN career_teams away ON away.id = f.away_team_id
        WHERE f.season_id = ?
          AND f.competition_id = ?
          AND f.round_no = ?
          AND f.cup_slot IS NOT NULL
        ORDER BY f.cup_slot
        """, (row, index) -> new CupFixture(
        row.getLong("id"),
        row.getObject("scheduled_on", LocalDate.class),
        row.getLong("home_team_id"),
        row.getLong("away_team_id"),
        row.getObject("home_goals", Integer.class), row.getString("home_team"), row.getString("away_team"),
        row.getBoolean("home_player"), row.getBoolean("away_player"),
        row.getBoolean("home_real"), row.getBoolean("away_real")),
        seasonId, competitionId, round);
  }

  boolean hasFixtureOnDate(long seasonId, LocalDate date) {
    return Boolean.TRUE.equals(jdbc.queryForObject("""
        SELECT EXISTS (
            SELECT 1
            FROM career_fixtures
            WHERE season_id = ? AND NOT foreign_fixture AND scheduled_on = ?
            UNION ALL
            SELECT 1 FROM career_competition_matchdays d
            JOIN career_competitions c ON c.id = d.competition_id
            WHERE c.season_id = ? AND d.scheduled_on = ? AND c.calendar_enabled
        )
        """, Boolean.class, seasonId, date, seasonId, date));
  }

  void insertNationalCupFixture(
      long seasonId,
      long competitionId,
      int round,
      int slot,
      LocalDate date,
      long homeTeamId,
      long awayTeamId) {
    jdbc.update("""
        INSERT INTO career_fixtures (
            season_id, competition_id, round_no, cup_slot, scheduled_on,
            home_team_id, away_team_id
        )
        VALUES (?, ?, ?, ?, ?, ?, ?)
        """, seasonId, competitionId, round, slot, date, homeTeamId, awayTeamId);
  }

  record PendingCupRound(
      long competitionId,
      int round,
      LocalDate scheduledOn,
      boolean playerParticipates) {
  }

  Optional<PendingCupRound> findNextPendingNationalCupRound(long seasonId) {
    return jdbc.query("""
        SELECT f.competition_id,
               f.round_no,
               MAX(f.scheduled_on) AS scheduled_on,
               BOOL_OR(home.player_controlled OR away.player_controlled)
                   AS player_participates
        FROM career_fixtures f
        JOIN career_competitions c
          ON c.id = f.competition_id AND c.season_id = f.season_id
        JOIN career_teams home
          ON home.id = f.home_team_id AND home.season_id = f.season_id
        JOIN career_teams away
          ON away.id = f.away_team_id AND away.season_id = f.season_id
        WHERE f.season_id = ?
          AND c.code = 'NATIONAL_CUP'
          AND c.national_cup_team_count IS NULL
          AND f.cup_slot IS NOT NULL
        GROUP BY f.competition_id, f.round_no
        HAVING BOOL_OR(f.home_goals IS NULL)
        ORDER BY scheduled_on, f.round_no
        LIMIT 1
        """, (row, index) -> new PendingCupRound(
        row.getLong("competition_id"),
        row.getInt("round_no"),
        row.getObject("scheduled_on", LocalDate.class),
        row.getBoolean("player_participates")),
        seasonId)
        .stream()
        .findFirst();
  }

  private static final String LEAGUE_START = """
        WITH league AS (
            SELECT c.id, c.season_id
            FROM career_competitions c
            JOIN career_seasons season ON season.id = c.season_id
            WHERE c.code = 'PILOT_LEAGUE' AND
        """;
  private static final String LEAGUE_TOTALS = """
        ),
        played AS (
            SELECT score.team_id, score.goals_for, score.goals_against
            FROM career_fixtures f
            JOIN league l
              ON l.season_id = f.season_id AND l.id = f.competition_id
            CROSS JOIN LATERAL (
                VALUES
                    (f.home_team_id, f.home_goals, f.away_goals),
                    (f.away_team_id, f.away_goals, f.home_goals)
            ) AS score(team_id, goals_for, goals_against)
            WHERE f.home_goals IS NOT NULL AND f.away_goals IS NOT NULL
        ),
        totals AS (
            SELECT t.season_id, t.id AS team_id,
                   t.name AS team_name,
                   t.player_controlled,
                   t.real_club_id,
                   COUNT(p.team_id) AS games_played,
                   COUNT(*) FILTER (WHERE p.goals_for > p.goals_against) AS wins,
                   COUNT(*) FILTER (WHERE p.goals_for = p.goals_against) AS draws,
                   COUNT(*) FILTER (WHERE p.goals_for < p.goals_against) AS losses,
                   COALESCE(SUM(p.goals_for), 0) AS goals_for,
                   COALESCE(SUM(p.goals_against), 0) AS goals_against,
                   SUM(CASE
                       WHEN p.goals_for > p.goals_against THEN 3
                       WHEN p.goals_for = p.goals_against THEN 1
                       ELSE 0
                   END) AS points
            FROM league l
            JOIN career_teams t ON t.season_id = l.season_id
            LEFT JOIN played p ON p.team_id = t.id
            WHERE EXISTS (
                SELECT 1 FROM career_fixtures f
                WHERE f.competition_id = l.id AND t.id IN (f.home_team_id, f.away_team_id)
            )
            GROUP BY t.id, t.name, t.player_controlled
        ),
        standings AS (
            SELECT ROW_NUMBER() OVER (
                       PARTITION BY season_id
                       ORDER BY points DESC,
                                (goals_for - goals_against) DESC,
                                goals_for DESC,
                                team_name ASC,
                                team_id ASC
                   ) AS rank_no,
                   totals.*,
                   goals_for - goals_against AS goal_difference
            FROM totals
        )
        """;
  private static final String SEASON_STANDINGS = LEAGUE_START + "season.id = ?" + LEAGUE_TOTALS;

  Optional<LocalDate> findLatestLeagueTitleBefore(long clubId, LocalDate startsOn) {
    return Optional.ofNullable(jdbc.queryForObject(LEAGUE_START + """
        season.club_id = ? AND season.starts_on < ? AND
        """ + SEASON_COMPLETED + LEAGUE_TOTALS + """
        SELECT MAX(s.starts_on)
        FROM standings
        JOIN career_seasons s ON s.id = standings.season_id
        WHERE standings.rank_no = 1 AND standings.player_controlled
        """, LocalDate.class, clubId, startsOn));
  }

  List<CareerLeagueStanding> findPilotLeagueStandings(long seasonId) {
    return jdbc.query(SEASON_STANDINGS + """
        SELECT standings.*, real.source, real.source_club_id
        FROM standings LEFT JOIN real_clubs real ON real.id = standings.real_club_id
        ORDER BY rank_no
        """, (row, index) -> new CareerLeagueStanding(
        row.getInt("rank_no"),
        row.getLong("team_id"),
        row.getString("team_name"),
        row.getBoolean("player_controlled"),
        row.getInt("games_played"),
        row.getInt("wins"),
        row.getInt("draws"),
        row.getInt("losses"),
        row.getInt("goals_for"),
        row.getInt("goals_against"),
        row.getInt("goal_difference"),
        row.getInt("points"),
        ClubLogoReference.from(row.getString("source"), row.getString("source_club_id"))), seasonId);
  }

  long insertSeason(long clubId, LocalDate startsOn) {
    return jdbc.queryForObject("""
        INSERT INTO career_seasons (club_id, starts_on)
        VALUES (?, ?)
        RETURNING id
        """, Long.class, clubId, startsOn);
  }

  long insertSeason(long clubId, LocalDate startsOn, SportingSeasonFormat format) {
    return jdbc.queryForObject("""
        INSERT INTO career_seasons (club_id, starts_on, sporting_format)
        VALUES (?, ?, ?)
        RETURNING id
        """, Long.class, clubId, startsOn, format.name());
  }

  List<Long> findRankedLeagueIdentities(long seasonId) {
    return jdbc.queryForList(SEASON_STANDINGS + """
        SELECT CASE WHEN player_controlled THEN 0 ELSE real_club_id END
        FROM standings
        WHERE player_controlled OR real_club_id IS NOT NULL
        ORDER BY rank_no
        """, Long.class, seasonId);
  }

  List<Long> findRankedRealLeagueClubs(long seasonId) {
    return jdbc.queryForList(SEASON_STANDINGS + """
        SELECT real_club_id
        FROM standings
        WHERE real_club_id IS NOT NULL AND NOT player_controlled
        ORDER BY rank_no
        """, Long.class, seasonId);
  }

  List<Long> findRealOpponentIds(long seasonId) {
    return jdbc.queryForList("""
        SELECT t.real_club_id FROM career_teams t
        WHERE t.season_id = ? AND t.real_club_id IS NOT NULL AND EXISTS (
            SELECT 1 FROM career_fixtures f JOIN career_competitions c ON c.id = f.competition_id
            WHERE f.season_id = t.season_id AND c.code = 'PILOT_LEAGUE' AND t.id IN (f.home_team_id, f.away_team_id)
        )
        ORDER BY t.id
        """, Long.class, seasonId);
  }

  String catalogLeagueName(long leagueId) {
    return jdbc.queryForObject("SELECT name FROM leagues WHERE id = ?", String.class, leagueId);
  }

  String findLeagueName(long seasonId) {
    return jdbc.queryForObject("""
        SELECT name FROM career_competitions WHERE season_id = ? AND code = 'PILOT_LEAGUE'
        """, String.class, seasonId);
  }

  long insertCompetition(long seasonId, String code, String name) {
    return jdbc.queryForObject("""
        INSERT INTO career_competitions (season_id, code, name)
        VALUES (?, ?, ?)
        RETURNING id
        """, Long.class, seasonId, code, name);
  }

  long insertTeam(long seasonId, String name, boolean playerControlled) {
    return jdbc.queryForObject("""
        INSERT INTO career_teams (season_id, name, player_controlled)
        VALUES (?, ?, ?)
        RETURNING id
        """, Long.class, seasonId, name, playerControlled);
  }

  void insertFixtures(
      long seasonId,
      long competitionId,
      LocalDate firstMatchDay,
      List<LeagueScheduleGenerator.Fixture> fixtures) {
    insertFixtures(seasonId, competitionId, fixtures, round -> firstMatchDay.plusWeeks(round - 1L));
  }

  void insertFixtures(long seasonId, long competitionId, List<LocalDate> roundDates,
      List<LeagueScheduleGenerator.Fixture> fixtures) {
    var dates = List.copyOf(roundDates);
    if (fixtures.stream().anyMatch(fixture -> fixture.round() < 1 || fixture.round() > dates.size())) {
      throw new IllegalArgumentException("Une journée du championnat n'a pas de créneau réservé.");
    }
    insertFixtures(seasonId, competitionId, fixtures, round -> dates.get(round - 1));
  }

  private void insertFixtures(long seasonId, long competitionId, List<LeagueScheduleGenerator.Fixture> fixtures,
      IntFunction<LocalDate> dateForRound) {
    CareerMultiRowInsert.execute(inserts, """
        INSERT INTO career_fixtures
            (season_id, competition_id, round_no, scheduled_on, home_team_id, away_team_id)
        VALUES :rows
        """, fixtures.stream().map(fixture -> new Object[]{seasonId, competitionId, fixture.round(),
            dateForRound.apply(fixture.round()), fixture.homeTeamId(), fixture.awayTeamId()}).toList());
  }
}
