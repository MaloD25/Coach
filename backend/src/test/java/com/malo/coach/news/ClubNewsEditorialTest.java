package com.malo.coach.news;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Optional;
import java.util.stream.LongStream;

import com.malo.coach.news.ClubMatchHistory.Result;
import com.malo.coach.news.ClubMatchHistory.Scorer;
import com.malo.coach.news.ClubMatchHistory.Totals;
import com.malo.coach.news.ClubNewsGenerator.MatchContext;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClubNewsEditorialTest {

    private static MatchContext match(long fixture, int scored, int conceded) {
        return new MatchContext(fixture, LocalDate.of(2026, 8, 15),
                "Coach FC", "Union Nord", true, scored, conceded, null, null);
    }

    @Test
    void findsVariationEvenWithRegularlySpacedFixtureIds() {
        var generator = new ClubNewsGenerator();
        var articles = LongStream.range(0, 120)
                .mapToObj(index -> match(120 + index * 12, 2, 1))
                .map(generator::generateMatchArticle)
                .toList();
        assertEquals(3L, articles.stream().map(a -> a.title()).distinct().count());
        assertEquals(6L, articles.stream().map(a -> a.description()).distinct().count());
    }

    @Test
    void catalogContainsAtLeastAHundredDistinctCompleteDescriptions() throws Exception {
        try (var reader = new BufferedReader(new InputStreamReader(
                ClubNewsEditorial.class.getResourceAsStream("/news/editorial.txt"), StandardCharsets.UTF_8))) {
            var descriptions = reader.lines().takeWhile(line -> !line.equals("[fun]"))
                    .filter(line -> !line.startsWith("[") && !line.isBlank()).toList();
            assertTrue(descriptions.size() >= 100);
            assertEquals(descriptions.size(), descriptions.stream()
                    .map(line -> line.replaceAll("%[0-9]+[$]s", "<donnée>")).distinct().count());
            for (String line : descriptions) {
                String rendered = line.formatted("A", "B.", "C", "D", "E.", "F", "G", "H", "I");
                assertTrue(rendered.endsWith("."), rendered);
            }
        }
    }

    @Test
    void describesTheFirstRecordedGoalWithoutClaimingCompleteHistoricalCoverage() {
        var articles = ClubPlayerNews.records(match(42, 1, 0),
                List.of(new Scorer(7, "Buteur", 1, 1, 1)), List.of(), List.of());
        assertEquals(1, articles.size());
        var article = articles.getFirst();
        assertEquals("record:player:7:first-goal", article.eventKey());
        assertEquals("Premier but recensé de Buteur", article.title());
        assertTrue(article.description().contains("son premier but recensé"));
    }

    @Test
    void publishesOneFictionalChronicleEveryEightMatchesWithoutRepeatingThe80GenericThemes() {
        var themes = new HashSet<String>();
        var stories = new HashSet<String>();
        for (int played = 1; played <= 640; played++) {
            assertEquals(played % 8 == 0, ClubNewsEditorial.hasChronicle(played));
            if (ClubNewsEditorial.hasChronicle(played)) {
                var match = match(played * 12L, 0, 0);
                var context = new ClubNewsEditorial.ChronicleContext("Coach FC", "Arène", "Rivaux", 0, 0, 0, 0);
                var article = ClubNewsEditorial.chronicle(match, played, context, () -> themes, Optional::empty);
                assertEquals(article, ClubNewsEditorial.chronicle(match, played, context, () -> themes, Optional::empty));
                assertEquals(ClubNewsRepository.Category.FUN, article.category());
                assertFalse(article.description().startsWith("Chronique fictive de Coach."));
                assertTrue(article.title().startsWith("Coach FC — ") || article.title().startsWith("Rivaux — "));
                assertTrue(themes.add(article.title()));
                assertTrue(stories.add(article.description()));

            }
        }
        assertEquals(80, themes.size());
        assertEquals(80, stories.size());
    }

    @Test
    void losingRunChroniclesRequireRealResultsAndDoNotRepeatRecentlyPublishedTitles() {
        var match = match(42, 0, 1);
        var five = new ClubNewsEditorial.ChronicleContext("Coach FC", "Arène", "Rivaux", 0, 1, 0, 5);
        var six = new ClubNewsEditorial.ChronicleContext("Coach FC", "Arène", "Rivaux", 0, 1, 0, 6);
        var fallback = ClubNewsEditorial.chronicle(match, 8, five, Set::of, Optional::empty);
        var first = ClubNewsEditorial.chronicle(match, 8, six, Set::of, Optional::empty);
        var other = ClubNewsEditorial.chronicle(match, 8, six, () -> Set.of(first.title()), Optional::empty);

        assertTrue(first.description().contains("6 défaites"));
        assertTrue(first.description().contains("Coach FC"));
        assertNotEquals(first.title(), other.title());
        assertEquals(fallback, ClubNewsEditorial.chronicle(match, 8, six,
                () -> Set.of(first.title(), other.title()), Optional::empty));
    }

    @Test
    void preservesAnEqualCollectiveRecordAndResetsCleanSheetStreakAfterConceding() {
        var current = new Result(2, 0);
        var before = new Totals(7, 9, 3, 2, 1, 3);
        var priorCleanSheet = new Result(0, 0);
        var interrupted = new ArrayList<>(List.of(priorCleanSheet, priorCleanSheet, new Result(0, 1), priorCleanSheet));
        var articles = ClubCollectiveNews.generate(match(10, 2, 0), current, before, interrupted);
        assertFalse(articles.stream().anyMatch(a -> a.eventKey().endsWith(":best-win")));
        assertFalse(articles.stream().anyMatch(a -> a.eventKey().contains(":clean-sheets:")));
        interrupted.add(2, priorCleanSheet);
        assertTrue(ClubCollectiveNews.generate(match(11, 2, 0), current, before, interrupted)
                .stream().anyMatch(a -> a.eventKey().endsWith(":clean-sheets:4")));
    }

    @Test
    void distinguishesAPlayerThresholdFromTyingOrBreakingTheClubRecord() {
        var former = new Scorer(1, "Ancien buteur", 10, 0, 0);
        var tied = ClubPlayerNews.records(match(1, 1, 0),
                List.of(former, new Scorer(2, "Buteur", 10, 1, 1)), List.of(), List.of());
        assertEquals(List.of("record:player:2:goals:10"), tied.stream().map(a -> a.eventKey()).toList());

        var broken = ClubPlayerNews.records(match(2, 1, 0),
                List.of(former, new Scorer(2, "Buteur", 11, 1, 1)), List.of(), List.of());
        assertEquals(List.of("match:2:top-scorer:2"), broken.stream().map(a -> a.eventKey()).toList());
    }
    @Test
    void separatesTheSeasonScoringAwardFromGoalsInWinningMatches() {
        var date = LocalDate.of(2027, 5, 1);
        var topScorer = new Scorer(1, "Premier buteur", 15, 0, 3);
        var mostWinningMatches = new Scorer(2, "Buteur régulier", 12, 0, 6);
        var separate = ClubPlayerNews.seasonAwards(7, date, List.of(topScorer, mostWinningMatches));
        assertEquals(List.of("season:7:top-scorer", "season:7:player-of-season"),
                separate.stream().map(a -> a.eventKey()).toList());
        assertTrue(separate.getLast().description().contains("6 victoires"));
        var combined = ClubPlayerNews.seasonAwards(7, date, List.of(topScorer));
        assertEquals(1, combined.size());
        assertTrue(combined.getFirst().title().startsWith("Joueur et meilleur buteur"));
    }
}
