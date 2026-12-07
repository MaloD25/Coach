package com.malo.coach.news;

import java.time.LocalDate;
import java.util.List;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "coach.catalog.import.enabled=false")
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class ClubNewsRepositoryTest {

    private static final LocalDate DATE =
            LocalDate.of(2026, 8, 15);

    @Container
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void configureDatabase(
            DynamicPropertyRegistry registry) {

        registry.add(
                "spring.datasource.url",
                postgres::getJdbcUrl);

        registry.add(
                "spring.datasource.username",
                postgres::getUsername);

        registry.add(
                "spring.datasource.password",
                postgres::getPassword);
    }

    @Autowired
    private ClubNewsRepository news;

    @Autowired
    private UserRepository users;

    @Autowired
    private ClubRepository clubs;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void fictionalChronicleCanNamePilotPlayersButKeepsRealPlayersAnonymous() {
        long club = createClub("news-fictional-opponent");
        long season = jdbc.queryForObject("INSERT INTO career_seasons (club_id, starts_on) VALUES (?, ?) RETURNING id",
                Long.class, club, DATE);
        long own = jdbc.queryForObject("""
                INSERT INTO career_teams (season_id, name, player_controlled) VALUES (?, 'Coach', true) RETURNING id
                """, Long.class, season);
        long pilot = jdbc.queryForObject("""
                INSERT INTO career_teams (season_id, name) VALUES (?, 'Pilote') RETURNING id
                """, Long.class, season);
        long league = jdbc.queryForObject("""
                INSERT INTO leagues (name, country, division_level) VALUES ('Championnat réel', 'France', 1) RETURNING id
                """, Long.class);
        long realClub = jdbc.queryForObject("""
                INSERT INTO real_clubs (name, league_id) VALUES ('Club réel', ?) RETURNING id
                """, Long.class, league);
        jdbc.update("INSERT INTO career_opponent_rosters VALUES (?, ?, 'Club réel')", club, realClub);
        long realTeam = jdbc.queryForObject("""
                INSERT INTO career_teams (season_id, name, opponent_career_club_id, real_club_id)
                VALUES (?, 'Club réel', ?, ?) RETURNING id
                """, Long.class, season, club, realClub);
        long competition = jdbc.queryForObject("""
                INSERT INTO career_competitions (season_id, code, name) VALUES (?, 'PILOT_LEAGUE', 'Ligue') RETURNING id
                """, Long.class, season);

        long pilotMatch = insertChronicleFixture(season, competition, own, pilot, "Joueur pilote");
        long realMatch = insertChronicleFixture(season, competition, own, realTeam, "Joueur réel");
        assertEquals("Joueur pilote", news.fictionalOpponentForChronicle(pilotMatch).orElseThrow());
        assertTrue(news.fictionalOpponentForChronicle(realMatch).isEmpty());
    }

    private long insertChronicleFixture(long season, long competition, long own, long opponent, String name) {
        long fixture = jdbc.queryForObject("""
                INSERT INTO career_fixtures (season_id, competition_id, round_no, scheduled_on,
                    home_team_id, away_team_id, home_goals, away_goals)
                VALUES (?, ?, 1, ?, ?, ?, 0, 0) RETURNING id
                """, Long.class, season, competition, DATE, own, opponent);
        jdbc.update("INSERT INTO career_match_coverage (fixture_id, source) VALUES (?, 'QUICK')", fixture);
        jdbc.update("""
                INSERT INTO career_match_performances (fixture_id, team_id, player_number, player_name, position, minutes, goals)
                SELECT ?, ?, number, ?, 'BU', 90, 0 FROM generate_series(1, 11) number
                """, fixture, opponent, name);
        return fixture;
    }

    @Test
    void readsOnlyAuthenticatedClubNewsWithStablePages() throws Exception {
        long own = createClub("news-api-own");
        long other = createClub("news-api-other");
        createClub("news-api-empty");
        news.insert(own, createArticle("one", DATE, "Premier"));
        news.insert(own, createArticle("two", DATE, "Second"));
        news.insert(other, createArticle("one", DATE.plusDays(1), "Autre club"));

        String path = "/api/clubs/me/news";
        mockMvc.perform(get(path)).andExpect(status().isForbidden());
        mockMvc.perform(get(path).with(user("news-api-without-club@test.fr")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(path).with(user("news-api-empty@test.fr")))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(get(path).with(user("news-api-own@test.fr")).param("limit", "101"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(path).with(user("news-api-own@test.fr")).param("limit", "1")
                        .param("clubId", Long.toString(other)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].date").value(DATE.toString()))
                .andExpect(jsonPath("$[0].title").value("Second"))
                .andExpect(jsonPath("$[0].score").doesNotHaveJsonPath());
        mockMvc.perform(get(path).with(user("news-api-own@test.fr")).param("offset", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Premier"));
    }

    @Test
    void attachesHistoricalAwardOnlyToItsPublishedArticleAndCareer() throws Exception {
        long owner = createClub("award-owner");
        long other = createClub("award-other");
        long season = jdbc.queryForObject("INSERT INTO career_seasons (club_id, starts_on) VALUES (?, ?) RETURNING id",
                Long.class, owner, DATE);
        jdbc.update("INSERT INTO career_seasons (club_id, starts_on) VALUES (?, ?)", owner, DATE.plusYears(1));
        long team = jdbc.queryForObject("""
                INSERT INTO career_teams (season_id, name) VALUES (?, 'Équipe historique') RETURNING id
                """, Long.class, season);
        jdbc.update("""
                INSERT INTO career_player_awards (season_id, scope, distinction, period_start, awarded_on,
                    winner_team_id, winner_player_number, winner_name, winner_team, winner_position,
                    appearances, goals, clean_sheets, points)
                VALUES (?, 'ALL', 'ballon-or', ?, ?, ?, 9, 'Joueur historique', 'Équipe historique', 'BU', 12, 4, 0, 130)
                """, season, DATE, DATE.plusYears(1), team);

        String key = "season:" + season + ":ALL:ballon-or:";
        news.insert(owner, new ClubNewsRepository.NewArticle(key + DATE.plusDays(1), DATE.plusYears(2),
                ClubNewsRepository.Category.AWARD, "Clé différente", "Article indépendant.", null));
        news.insert(owner, new ClubNewsRepository.NewArticle(key + DATE, DATE.plusYears(1),
                ClubNewsRepository.Category.AWARD, "Distinction historique", "Texte d’origine.", null));
        news.insert(other, new ClubNewsRepository.NewArticle(key + DATE, DATE.plusYears(1),
                ClubNewsRepository.Category.AWARD, "Article de l’autre club", "Son propre article.", null));

        String path = "/api/clubs/me/news";
        mockMvc.perform(get(path).with(user("award-owner@test.fr")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ballonOr").doesNotHaveJsonPath())
                .andExpect(jsonPath("$[1].description").value("Texte d’origine."))
                .andExpect(jsonPath("$[1].ballonOr.seasonId").value((int) season))
                .andExpect(jsonPath("$[1].ballonOr.startsOn").value(DATE.toString()))
                .andExpect(jsonPath("$[1].ballonOr.historicalWinner.points").value(130))
                .andExpect(jsonPath("$[1].ballonOr.snapshot").doesNotExist());
        mockMvc.perform(get(path).with(user("award-other@test.fr")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ballonOr").doesNotHaveJsonPath());
    }

    @Test
    void prioritizesTrophiesRecordsAndAwardsOnTheSameDateAcrossPages() {
        long club = createClub("news-priority");
        for (var category : List.of(ClubNewsRepository.Category.MATCH, ClubNewsRepository.Category.RECORD,
                ClubNewsRepository.Category.TROPHY, ClubNewsRepository.Category.FUN,
                ClubNewsRepository.Category.AWARD, ClubNewsRepository.Category.RECRUITMENT)) {
            news.insert(club, new ClubNewsRepository.NewArticle(category.name(), DATE, category,
                    category.name(), "Description", null));
        }
        assertEquals(List.of(ClubNewsRepository.Category.TROPHY, ClubNewsRepository.Category.RECORD),
                news.findPage(club, 2, 0).stream().map(ClubNewsRepository.Article::category).toList());
        assertEquals(List.of(ClubNewsRepository.Category.AWARD, ClubNewsRepository.Category.RECRUITMENT,
                        ClubNewsRepository.Category.MATCH, ClubNewsRepository.Category.FUN),
                news.findPage(club, 4, 2).stream().map(ClubNewsRepository.Article::category).toList());
    }

    private long createClub(String key) {

        User owner = users.saveAndFlush(
                new User(
                        key,
                        key + "@test.fr",
                        "hashedPassword"));

        Club club = clubs.saveAndFlush(
                new Club(
                        owner,
                        "Coach FC",
                        "Coach Arena",
                        "Montpellier",
                        "France"));

        return club.getId();
    }

    private ClubNewsRepository.NewArticle createArticle(
            String eventKey,
            LocalDate date,
            String title) {

        return new ClubNewsRepository.NewArticle(
                eventKey,
                date,
                ClubNewsRepository.Category.RECORD,
                title,
                "Description de test",
                null);
    }

    @Test
    void returnsEmptyNewsForNewClub() {

        long clubId = createClub("news-empty");

        assertTrue(
                news.findLatest(clubId, 3).isEmpty());
    }

    @Test
    void storesAndReadsMatchArticle() {

        long clubId = createClub("news-match");

        var score = new ClubNewsRepository.Score(
                "Coach FC",
                "Union Nord",
                3,
                1);

        var article = new ClubNewsRepository.NewArticle(
                "match:42:result",
                DATE,
                ClubNewsRepository.Category.MATCH,
                "Une belle victoire",
                "Coach FC remporte son match.",
                score);

        assertTrue(news.insert(clubId, article));

        var articles = news.findLatest(clubId, 3);

        assertEquals(1, articles.size());

        var saved = articles.getFirst();

        assertNotNull(saved.id());
        assertEquals(DATE, saved.date());

        assertEquals(
                ClubNewsRepository.Category.MATCH,
                saved.category());

        assertEquals(
                "Une belle victoire",
                saved.title());

        assertEquals(
                "Coach FC remporte son match.",
                saved.description());

        assertEquals(score, saved.score());
    }

    @Test
    void preventsDuplicateArticles() {

        long clubId = createClub("news-duplicate");

        var article = createArticle(
                "record:goals:100",
                DATE,
                "Cent buts historiques");

        assertTrue(news.insert(clubId, article));

        assertFalse(news.insert(clubId, article));

        assertEquals(
                1,
                news.findLatest(clubId, 10).size());
    }

    @Test
    void isolatesNewsBetweenClubs() {

        long firstClub = createClub("news-first");

        long secondClub = createClub("news-second");

        news.insert(
                firstClub,
                createArticle(
                        "record:goals:100",
                        DATE,
                        "Premier club"));

        news.insert(
                secondClub,
                createArticle(
                        "record:goals:100",
                        DATE,
                        "Second club"));

        var firstArticles =
                news.findLatest(firstClub, 10);

        var secondArticles =
                news.findLatest(secondClub, 10);

        assertEquals(1, firstArticles.size());

        assertEquals(1, secondArticles.size());

        assertEquals(
                "Premier club",
                firstArticles.getFirst().title());

        assertEquals(
                "Second club",
                secondArticles.getFirst().title());
    }

    @Test
    void returnsLatestArticlesInStableOrder() {

        long clubId = createClub("news-order");

        news.insert(
                clubId,
                createArticle(
                        "event:1",
                        DATE,
                        "Premier article"));

        news.insert(
                clubId,
                createArticle(
                        "event:2",
                        DATE.plusDays(7),
                        "Deuxième article"));

        news.insert(
                clubId,
                createArticle(
                        "event:3",
                        DATE.plusDays(7),
                        "Troisième article"));

        news.insert(
                clubId,
                createArticle(
                        "event:4",
                        DATE.minusDays(7),
                        "Ancien article"));

        var articles = news.findLatest(clubId, 3);

        assertEquals(3, articles.size());

        assertEquals(
                "Troisième article",
                articles.get(0).title());

        assertEquals(
                "Deuxième article",
                articles.get(1).title());

        assertEquals(
                "Premier article",
                articles.get(2).title());
    }

    @Test
    void storesArticlesWithoutMatchScore() {

        long clubId = createClub("news-no-score");

        news.insert(
                clubId,
                createArticle(
                        "record:wins:50",
                        DATE,
                        "Cinquante victoires"));

        var article =
                news.findLatest(clubId, 1).getFirst();

        assertNull(article.score());
    }
}
