package com.malo.coach.news;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.malo.coach.news.ClubNewsGenerator.MatchContext;
import com.malo.coach.news.ClubNewsRepository.Category;
import com.malo.coach.news.ClubNewsRepository.Score;

import static org.junit.jupiter.api.Assertions.*;

class ClubNewsGeneratorTest {

    private static final LocalDate DATE = LocalDate.of(2026, 8, 15);

    private final ClubNewsGenerator generator = new ClubNewsGenerator();

    private MatchContext homeMatch(
            long fixtureId,
            int homeGoals,
            int awayGoals) {

        return new MatchContext(
                fixtureId,
                DATE,
                "Coach FC",
                "Union Nord",
                true,
                homeGoals,
                awayGoals,
                null,
                null);
    }

    @Test
    void generatesArticleForHomeVictory() {

        var article = generator.generateMatchArticle(
                homeMatch(42, 2, 1));

        assertEquals(
                "match:42:result",
                article.eventKey());

        assertEquals(DATE, article.date());

        assertEquals(Category.MATCH, article.category());

        assertEquals(
                "Une victoire qui fait du bien",
                article.title());

        assertTrue(
                article.description().contains(
                        "Union Nord doit laisser le dernier mot à Coach FC"));

        assertEquals(
                new Score("Coach FC", "Union Nord", 2, 1),
                article.score());
    }

    @Test
    void identifiesVictoryWhenClubPlaysAway() {

        var match = new MatchContext(
                42,
                DATE,
                "Union Nord",
                "Coach FC",
                false,
                0,
                2,
                null,
                null);

        var article = generator.generateMatchArticle(match);

        assertTrue(
                article.description().contains(
                        "Union Nord doit laisser le dernier mot à Coach FC"));

        assertTrue(
                article.description().contains("2-0"));

        assertEquals(
                new Score("Union Nord", "Coach FC", 0, 2),
                article.score());
    }

    @Test
    void generatesArticleForLargeVictory() {

        var article = generator.generateMatchArticle(
                homeMatch(42, 6, 0));

        assertEquals(
                "Une véritable démonstration !",
                article.title());

        assertTrue(
                article.description().contains(
                        "Le 6-0 face à Union Nord est celui d’une victoire sans discussion"));
    }

    @Test
    void generatesArticleForLargeDefeat() {

        var article = generator.generateMatchArticle(
                homeMatch(42, 0, 4));

        assertEquals(
                "Une journée à oublier",
                article.title());

        assertTrue(
                article.description().contains(
                        "Union Nord signe un large succès et laisse Coach FC devant un score sans appel"));
    }

    @Test
    void generatesArticleForHighScoringDraw() {

        var article = generator.generateMatchArticle(
                homeMatch(42, 3, 3));

        assertEquals(
                "Un festival de buts !",
                article.title());

        assertTrue(
                article.description().contains(
                        "6 buts"));

        assertTrue(
                article.description().contains(
                        "match nul"));
    }

    @Test
    void generatesArticleForRegularDraw() {

        var article = generator.generateMatchArticle(
                homeMatch(42, 1, 1));

        assertEquals(
                "Les deux équipes se neutralisent",
                article.title());

        assertTrue(
                article.description().contains("1-1"));
    }

    @Test
    void generatesArticleForRegularDefeat() {

        var article = generator.generateMatchArticle(
                homeMatch(42, 0, 1));

        assertEquals(
                "Le club devra rebondir",
                article.title());

        assertTrue(
                article.description().contains(
                        "Coach FC s'incline"));
    }

    @Test
    void generatesArticleForAwayPenaltyVictory() {

        var match = new MatchContext(
                42,
                DATE,
                "Union Nord",
                "Coach FC",
                false,
                1,
                1,
                4,
                5);

        var article = generator.generateMatchArticle(match);

        assertEquals(
                "Le club garde son sang-froid",
                article.title());

        assertTrue(
                article.description().contains(
                        "voir Coach FC l’emporter"));

        assertTrue(
                article.description().contains("5-4"));

        // Les tirs au but ne modifient pas le score du match.

        assertEquals(
                new Score("Union Nord", "Coach FC", 1, 1),
                article.score());
    }

    @Test
    void generatesArticleForPenaltyDefeat() {

        var match = new MatchContext(
                42,
                DATE,
                "Coach FC",
                "Union Nord",
                true,
                2,
                2,
                3,
                4);

        var article = generator.generateMatchArticle(match);

        assertEquals(
                "Cruelle désillusion aux tirs au but",
                article.title());

        assertTrue(
                article.description().contains("3-4"));
    }

    @Test
    void producesDifferentTitlesForDifferentMatches() {

        var first = generator.generateMatchArticle(
                homeMatch(42, 2, 1));

        var second = generator.generateMatchArticle(
                homeMatch(43, 2, 1));

        var third = generator.generateMatchArticle(
                homeMatch(44, 2, 1));

        assertNotEquals(first.title(), second.title());

        assertNotEquals(second.title(), third.title());

        assertNotEquals(first.title(), third.title());
    }

    @Test
    void generatesStableArticleForSameMatch() {

        var match = homeMatch(42, 3, 1);

        var first = generator.generateMatchArticle(match);

        var second = generator.generateMatchArticle(match);

        assertEquals(first, second);
    }

    @Test
    void generatesArticleForBrace() {

        var article = generator.generatePerformanceArticle(
                homeMatch(42, 2, 0),
                15,
                "Mbappé",
                2);

        assertEquals(Category.PERFORMANCE, article.category());

        assertEquals(
                "match:42:performance:15",
                article.eventKey());

        assertEquals(DATE, article.date());

        assertTrue(article.title().contains("Mbappé"));

        assertTrue(article.description().contains("doublé"));

        assertNull(article.score());
    }

    @Test
    void generatesArticleForHatTrick() {

        var article = generator.generatePerformanceArticle(
                homeMatch(42, 3, 0),
                15,
                "Haaland",
                3);

        assertTrue(article.title().contains("Haaland"));

        assertTrue(
                article.description().contains("trois buts"));
    }

    @Test
    void generatesArticleForFourGoals() {

        var article = generator.generatePerformanceArticle(
                homeMatch(42, 4, 0),
                15,
                "Kane",
                4);

        assertTrue(article.title().contains("Kane"));

        assertTrue(
                article.description().contains("quatre buts"));
    }

    @Test
    void generatesArticleForExceptionalPerformance() {

        var article = generator.generatePerformanceArticle(
                homeMatch(42, 5, 0),
                15,
                "Salah",
                5);

        assertTrue(article.title().contains("Salah"));

        assertTrue(article.description().contains("5 buts"));
    }

    @Test
    void rejectsSingleGoalPerformance() {

        assertThrows(
                IllegalArgumentException.class,
                () -> generator.generatePerformanceArticle(
                        homeMatch(42, 1, 0),
                        15,
                        "Mbappé",
                        1));
    }

    @Test
    void createsDifferentEventKeysForDifferentScorers() {

        var match = homeMatch(42, 5, 0);

        var first = generator.generatePerformanceArticle(
                match, 15, "Mbappé", 2);

        var second = generator.generatePerformanceArticle(
                match, 23, "Haaland", 3);

        assertNotEquals(
                first.eventKey(),
                second.eventKey());
    }

    @Test
    void publishesGoalMilestoneWhenThresholdIsCrossed() {

        var articles = generator.generateRecordArticles(
                homeMatch(42, 4, 0),
                102,
                8,
                1);

        assertEquals(1, articles.size());

        var article = articles.getFirst();

        assertEquals(
                "record:goals:100",
                article.eventKey());

        assertEquals(Category.RECORD, article.category());

        assertEquals(DATE, article.date());

        assertTrue(article.description().contains("100"));
    }

    @Test
    void doesNotPublishPreviouslyReachedGoalMilestones() {

        var articles = generator.generateRecordArticles(
                homeMatch(42, 3, 0),
                303,
                62,
                1);

        assertTrue(articles.isEmpty());
    }

    @Test
    void publishesWinMilestone() {

        var articles = generator.generateRecordArticles(
                homeMatch(42, 2, 0),
                35,
                10,
                1);

        assertEquals(1, articles.size());

        assertEquals(
                "record:wins:10",
                articles.getFirst().eventKey());
    }

    @Test
    void publishesThirdConsecutiveVictory() {

        var articles = generator.generateRecordArticles(
                homeMatch(42, 1, 0),
                12,
                3,
                3);

        assertEquals(1, articles.size());

        assertEquals(
                "match:42:win-streak:3",
                articles.getFirst().eventKey());
    }

    @Test
    void doesNotPublishAtFourthConsecutiveVictory() {

        var articles = generator.generateRecordArticles(
                homeMatch(42, 1, 0),
                12,
                4,
                4);

        assertTrue(articles.isEmpty());
    }

    @Test
    void publishesTenthButNotEleventhConsecutiveVictory() {

        var tenth = generator.generateRecordArticles(
                homeMatch(42, 1, 0),
                20,
                20,
                10);

        assertEquals(1, tenth.size());

        assertEquals(
                "match:42:win-streak:10",
                tenth.getFirst().eventKey());

        var eleventh = generator.generateRecordArticles(
                homeMatch(43, 1, 0),
                21,
                21,
                11);

        assertTrue(eleventh.isEmpty());
    }

    @Test
    void doesNotPublishVictoryRecordAfterDefeat() {

        var articles = generator.generateRecordArticles(
                homeMatch(42, 0, 2),
                35,
                10,
                0);

        assertTrue(articles.isEmpty());
    }

    @Test
    void publishesMultipleRecordsForSameMatch() {

        var articles = generator.generateRecordArticles(
                homeMatch(42, 2, 0),
                100,
                25,
                5);

        assertEquals(3, articles.size());

        assertTrue(articles.stream().anyMatch(
                article -> article.eventKey()
                        .equals("record:goals:100")));

        assertTrue(articles.stream().anyMatch(
                article -> article.eventKey()
                        .equals("record:wins:25")));

        assertTrue(articles.stream().anyMatch(
                article -> article.eventKey()
                        .equals("match:42:win-streak:5")));
    }
}