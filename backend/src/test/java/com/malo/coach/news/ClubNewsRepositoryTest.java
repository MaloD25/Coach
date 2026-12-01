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