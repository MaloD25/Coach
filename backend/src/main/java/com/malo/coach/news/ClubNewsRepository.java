package com.malo.coach.news;

import com.fasterxml.jackson.annotation.JsonInclude;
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
                    id,
                    article_date,
                    category,
                    title,
                    description,
                    home_team,
                    away_team,
                    home_goals,
                    away_goals

                FROM club_news

                WHERE club_id = ?

                ORDER BY article_date DESC,
                    CASE category WHEN 'TROPHY' THEN 0 WHEN 'RECORD' THEN 1
                        WHEN 'AWARD' THEN 2 WHEN 'FUN' THEN 4 ELSE 3 END,
                    id DESC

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
                            score);
                },
                clubId,
                limit,
                offset);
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
            Score score) {
    }
}
