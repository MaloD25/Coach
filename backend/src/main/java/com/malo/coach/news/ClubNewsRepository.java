package com.malo.coach.news;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonRawValue;
import com.malo.coach.catalog.organization.ClubLogoReference;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ClubNewsRepository {

    private final JdbcTemplate jdbc;

    public ClubNewsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean insert(
            long clubId,
            NewArticle article) {

        Score score = article.score();

        int inserted = jdbc.update("""
                INSERT INTO club_news (
                    club_id,
                    event_key,
                    article_date,
                    category,
                    title,
                    description,
                    home_team,
                    away_team,
                    home_goals,
                    away_goals
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)

                ON CONFLICT (club_id, event_key)
                DO NOTHING
                """,
                clubId,
                article.eventKey(),
                article.date(),
                article.category().name(),
                article.title(),
                article.description(),
                score == null ? null : score.homeTeam(),
                score == null ? null : score.awayTeam(),
                score == null ? null : score.homeGoals(),
                score == null ? null : score.awayGoals());

        return inserted == 1;
    }

    List<String> recentChronicleTitles(long clubId) {
        return jdbc.queryForList("""
                SELECT title FROM club_news
                WHERE club_id = ? AND category = 'FUN'
                ORDER BY article_date DESC, id DESC
                LIMIT 80
                """, String.class, clubId);
    }

    Optional<String> fictionalOpponentForChronicle(long fixture) {
        return jdbc.queryForList("""
                SELECT p.player_name
                FROM career_match_performances p
                JOIN career_teams t ON t.id = p.team_id
                WHERE p.fixture_id = ? AND NOT t.player_controlled AND t.real_club_id IS NULL AND p.minutes > 0
                ORDER BY p.player_number
                LIMIT 1 OFFSET ?
                """, String.class, fixture, Math.floorMod(fixture, 11)).stream().findFirst();
    }

    public List<Article> findLatest(
            long clubId,
            int limit) {

        return findPage(clubId, limit, 0);
    }

    public List<Article> findPage(long clubId, int limit, long offset) {
        if (limit < 1 || limit > 100 || offset < 0) {
            throw new IllegalArgumentException(
                    "La pagination est invalide.");
        }

        return jdbc.query("""
                SELECT
                    news.id,
                    article_date,
                    category,
                    title,
                    description,
                    news.home_team,
                    news.away_team,
                    news.home_goals,
                    news.away_goals,
                    CASE WHEN home.player_controlled THEN true
                         WHEN away.player_controlled THEN false END AS player_at_home,
                    home_club.source AS home_source, home_club.source_club_id AS home_source_id,
                    away_club.source AS away_source, away_club.source_club_id AS away_source_id,
                    award_season.id AS award_season_id, award_season.starts_on AS award_starts_on,
                    award.ballon_or_snapshot::text AS award_snapshot,
                    award.winner_name, award.winner_team, award.winner_position,
                    award.appearances, award.goals, award.clean_sheets, award.points,
                    CASE
                        WHEN award.season_id IS NULL THEN NULL
                        WHEN award.ballon_or_snapshot IS NOT NULL THEN 'INTERNATIONAL'
                        WHEN EXISTS (
                            SELECT 1 FROM career_fixtures f
                            JOIN career_competitions c ON c.id = f.competition_id
                            JOIN career_teams t ON t.season_id = f.season_id AND t.id IN (f.home_team_id, f.away_team_id)
                            WHERE f.season_id = award.season_id AND c.code = 'PILOT_LEAGUE' AND t.real_club_id IS NOT NULL
                        ) THEN 'HISTORICAL'
                        ELSE 'PILOT'
                    END AS award_scope

                FROM club_news news
                LEFT JOIN LATERAL (
                    SELECT substring(news.event_key FROM '^match:([1-9][0-9]{0,18})(:|$)') AS fixture_key,
                        substring(news.event_key FROM '^season:([1-9][0-9]{0,18}):ALL:ballon-or:') AS award_season_key
                ) key ON true
                LEFT JOIN career_fixtures fixture ON fixture.id = CASE
                    WHEN pg_input_is_valid(key.fixture_key, 'bigint') THEN key.fixture_key::bigint
                END
                LEFT JOIN career_seasons season ON season.id = fixture.season_id AND season.club_id = news.club_id
                LEFT JOIN career_teams home ON home.id = fixture.home_team_id AND home.season_id = season.id
                LEFT JOIN career_teams away ON away.id = fixture.away_team_id AND away.season_id = season.id
                LEFT JOIN real_clubs home_club ON home_club.id = home.real_club_id
                LEFT JOIN real_clubs away_club ON away_club.id = away.real_club_id
                LEFT JOIN career_seasons award_season ON award_season.club_id = news.club_id
                    AND award_season.id = CASE WHEN pg_input_is_valid(key.award_season_key, 'bigint')
                        THEN key.award_season_key::bigint END
                LEFT JOIN career_player_awards award ON news.category = 'AWARD'
                    AND award.season_id = award_season.id AND award.scope = 'ALL'
                    AND award.distinction = 'ballon-or' AND award.period_start = award_season.starts_on
                    AND news.event_key = 'season:' || award_season.id || ':ALL:ballon-or:' || to_char(award.period_start, 'YYYY-MM-DD')
                    AND news.article_date = award.awarded_on

                WHERE news.club_id = ?

                ORDER BY article_date DESC,
                    CASE category WHEN 'TROPHY' THEN 0 WHEN 'RECORD' THEN 1
                        WHEN 'AWARD' THEN 2 WHEN 'FUN' THEN 4 ELSE 3 END,
                    news.id DESC

                LIMIT ? OFFSET ?
                """,
                (row, index) -> {

                    Integer homeGoals =
                            row.getObject(
                                    "home_goals",
                                    Integer.class);

                    Score score = homeGoals == null
                            ? null
                            : new Score(
                                    row.getString("home_team"),
                                    row.getString("away_team"),
                                    homeGoals,
                                    row.getInt("away_goals"));

                    return new Article(
                            row.getString("id"),
                            row.getObject(
                                    "article_date",
                                    LocalDate.class),
                            Category.valueOf(
                                    row.getString("category")),
                            row.getString("title"),
                            row.getString("description"),
                            score,
                            ClubLogoReference.from(row.getString("home_source"), row.getString("home_source_id")),
                            ClubLogoReference.from(row.getString("away_source"), row.getString("away_source_id")),
                            row.getObject("player_at_home", Boolean.class),
                            readBallonOr(row));
                },
                clubId,
                limit,
                offset);
    }

    private static BallonOrArticle readBallonOr(ResultSet row) throws SQLException {
        var scope = row.getString("award_scope");
        if (scope == null) return null;

        var snapshot = row.getString("award_snapshot");
        var winner = snapshot == null ? new HistoricalBallonOrWinner(
                row.getString("winner_name"), row.getString("winner_team"), row.getString("winner_position"),
                row.getInt("appearances"), row.getInt("goals"), row.getInt("clean_sheets"), row.getLong("points")) : null;
        return new BallonOrArticle(row.getLong("award_season_id"),
                row.getObject("award_starts_on", LocalDate.class), scope, snapshot, winner);
    }

    public enum Category {

        MATCH,
        PERFORMANCE,
        RECORD,
        TROPHY,
        AWARD,
        RECRUITMENT,
        FUN
    }

    public record Score(
            String homeTeam,
            String awayTeam,
            int homeGoals,
            int awayGoals) {
    }

    public record NewArticle(
            String eventKey,
            LocalDate date,
            Category category,
            String title,
            String description,
            Score score) {
    }

    public record Article(
            String id,
            LocalDate date,
            Category category,
            String title,
            String description,
            @JsonInclude(JsonInclude.Include.NON_NULL)
            Score score,
            Long homeClubLogoId,
            Long awayClubLogoId,
            Boolean playerAtHome,
            @JsonInclude(JsonInclude.Include.NON_NULL)
            BallonOrArticle ballonOr) {
    }

    public record BallonOrArticle(long seasonId, LocalDate startsOn, String scope,
            // JSONB is already validated and is the same document the season report reads.
            @JsonRawValue String snapshot, HistoricalBallonOrWinner historicalWinner) {
    }

    public record HistoricalBallonOrWinner(String name, String team, String position, int appearances,
            int goals, int cleanSheets, long points) {
    }
}
