package com.malo.coach.news;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.malo.coach.calendar.CareerMatch;
import com.malo.coach.calendar.CareerSeasonReportRepository;
import com.malo.coach.calendar.CareerSeasonReportRepository.CupWinner;
import com.malo.coach.calendar.ClubHistoryService;
import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.news.ClubNewsGenerator.MatchContext;
import com.malo.coach.news.ClubNewsRepository.Category;
import com.malo.coach.news.ClubNewsRepository.NewArticle;
import com.malo.coach.news.CompetitionAwardWriter.Winner;
import com.malo.coach.news.MatchEditorialFacts.Moment;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EditorialPreviewTest {
    private static final LocalDate DATE = LocalDate.of(2030, 9, 21);
    private final ClubNewsGenerator generator = new ClubNewsGenerator();

    @Test
    void explainsAwardsWithFactsRelevantToEachPosition() {
        var attacker = new Winner(1, "Louis Leroy", "FC Valmont", "BU", 5, 6, 3, null, 0, 0);
        var defender = new Winner(2, "Léo Moreau", "AC Rivière", "DC", 4, 1, 3, null, 0, 0);
        var goalkeeper = new Winner(3, "Jules Perrin", "Union Nord", "G", 4, 0, 2, 1L, 0, 0);

        var attack = award("month", attacker, DATE, DATE);
        assertTrue(attack.description().contains("6 buts en 5 apparitions"));
        assertTrue(attack.description().contains("du FC Valmont"));
        assertFalse(attack.description().contains("sans encaisser"));
        assertFalse(attack.description().contains("le avant-centre"));

        var defense = award("month", defender, DATE, DATE);
        assertTrue(defense.description().contains("défenseur central de l’AC Rivière"));
        assertTrue(defense.description().contains("un but"));
        assertTrue(defense.description().contains("3 matchs sans encaisser"));

        var saves = award("month", goalkeeper, DATE, DATE);
        assertTrue(saves.description().contains("un arrêt en direct"));
        assertFalse(saves.description().contains("0 buts"));
        var quickOnly = new Winner(4, "Jules Perrin", "Union Nord", "G", 3, 0, 2, null, 0, 0);
        assertFalse(award("month", quickOnly, DATE, DATE).description().contains("arrêt"));
        assertEquals("une apparition", SportsFrench.appearances(1));
        assertEquals(List.of("gardien", "défenseur central", "latéral gauche", "latéral droit", "milieu défensif",
                "milieu de terrain", "milieu offensif", "ailier gauche", "ailier droit", "avant-centre"),
                List.of("G", "DC", "DG", "DD", "MDC", "MC", "MOC", "AG", "AD", "BU").stream()
                        .map(SportsFrench::position).toList());
    }

    @Test
    void tellsTheComebackOnceAndDoesNotInventTheOpponentsContribution() {
        var article = comeback();
        assertTrue(article.title().contains("À dix"));
        assertTrue(article.title().contains("renverse"));
        assertTrue(article.description().contains("3–2"));
        assertTrue(article.description().contains("Malo Garnier"));
        assertTrue(article.description().contains("Louis Leroy"));
        assertEquals(1, article.description().split("90e minute", -1).length - 1);
        assertEquals(3, article.score().homeGoals());
    }

    @Test
    void drawsANameOnlyForMildStoriesAndUsesTheRivalTeamForThoseStories() {
        var context = new ClubNewsEditorial.ChronicleContext("Coach FC", "Stade des Lions", "FC Valmont",
                0, 0, 0, 0);
        int named = 0;
        for (int played = 8; played <= 640; played += 8) {
            var withoutName = ClubNewsEditorial.chronicle(match(played, 0, 0), played, context,
                    Set::of, Optional::empty);
            var withName = ClubNewsEditorial.chronicle(match(played, 0, 0), played, context,
                    Set::of, () -> Optional.of("Louis Leroy"));
            assertEquals(Category.FUN, withName.category());
            if (!withoutName.equals(withName)) {
                named++;
                assertTrue(withName.title().startsWith("FC Valmont — "));
                assertTrue(withName.description().contains("Louis Leroy"));
                assertTrue(withoutName.description().contains("Un joueur du club"));
                assertTrue(withName.title().contains("dégradé") || withName.title().contains("FIFA")
                        || withName.title().contains("selfies"));
            }
        }
        assertEquals(3, named);
    }

    @Test
    void producesReadableExamplesAcrossTheJournal() throws Exception {
        var articles = new ArrayList<>(List.of(generator.generateMatchArticle(match(42, 2, 1)),
                generator.generateMatchArticle(match(43, 0, 0)), generator.generateMatchArticle(match(44, 3, 3)),
                generator.generateMatchArticle(match(45, 0, 4)), comeback(),
                generator.generateMatchArticle(match(46, 2, 2),
                        new MatchEditorialFacts(null, null, null, new Moment(89, "Jules Perrin"),
                                null, null, 0, 2, false)),
                generator.generatePerformanceArticle(match(47, 2, 0), 11, "Louis Leroy", 2),
                generator.generatePerformanceArticle(match(48, 4, 0), 11, "Louis Leroy", 4),
                ClubRecruitmentNews.recruitArticle("pack:1", DATE, 1, 11, "Léo Moreau", "DC", CardTier.STAR, false),
                ClubRecruitmentNews.recruitArticle("pack:2", DATE, 2, 17, "Jules Perrin", "G", CardTier.TITULAIRE, true)));
        articles.addAll(generator.generateRecordArticles(match(49, 3, 0), 101, 25, 5));

        var reports = mock(CareerSeasonReportRepository.class);
        var history = mock(ClubHistoryService.class);
        when(reports.findCupWinner(7)).thenReturn(Optional.of(new CupWinner(7, "Coach FC", true)));
        when(history.findLatestTrophySeasonBefore(1, DATE)).thenReturn(Optional.empty());
        var cup = new CareerMatch(50, "NATIONAL_CUP", "Coupe nationale", 3, DATE,
                "Coach FC", "Union Nord", true, 2, 1, null, null);
        articles.addAll(new ClubCompetitionNews(history, reports, null).publishable(1, 7, DATE, cup, null));

        var striker = new Winner(15, "Louis Leroy", "FC Valmont", "BU", 5, 6, 3, null, 0, 0);
        var defender = new Winner(11, "Léo Moreau", "AC Rivière", "DC", 4, 2, 3, null, 0, 0);
        var keeper = new Winner(13, "Jules Perrin", "Union Nord", "G", 4, 0, 2, 9L, 0, 0);
        articles.add(award("month", striker, DATE.plusMonths(1), DATE.plusMonths(1)));
        articles.add(award("month", defender, DATE, DATE));
        articles.add(award("month", keeper, DATE.minusMonths(1), DATE.minusMonths(1)));
        articles.add(award("player-of-season", new Winner(12, "Louis Leroy", "FC Valmont", "BU",
                14, 17, 7, null, 0, 0), DATE, DATE.plusMonths(3)));
        articles.add(award("player-of-season", new Winner(13, "Léo Moreau", "AC Rivière", "DC",
                13, 3, 8, null, 0, 0), DATE, DATE.plusMonths(2)));
        articles.add(award("top-scorer", new Winner(11, "Louis Leroy", "FC Valmont", "BU",
                14, 17, 7, null, 0, 0), DATE, DATE.plusMonths(3)));
        articles.add(award("ballon-or", new Winner(12, "Louis Leroy", "FC Valmont", "BU",
                20, 25, 5, null, 6, 8), DATE, DATE.plusYears(1)));
        articles.add(award("ballon-or", new Winner(11, "Jules Perrin", "Union Nord", "G",
                19, 0, 11, 12L, 5, 0), DATE, DATE.plusYears(2)));

        articles.add(chronicle(8, 0, 2, 0, 6));
        articles.add(chronicle(16, 2, 0, 5, 0));
        articles.add(chronicle(24, 5, 1, 1, 0));
        for (int played = 8; played <= 640; played += 8) {
            var sample = chronicle(played, 1, 1, 0, 0);
            if (sample.description().contains("Louis Leroy")) {
                articles.add(sample);
                break;
            }
        }

        assertTrue(articles.size() >= 24);
        for (var article : articles) {
            String text = article.title() + " " + article.description();
            for (String banned : List.of("but(s)", "apparition(s)", "match(s)", "Poste DC", "indice de performance",
                    "simulation officielle", "60 minutes jouées", "Chronique fictive de Coach.", "revient à le ",
                    "égalisation signé par")) {
                assertFalse(text.contains(banned), text);
            }
        }

        String destination = System.getProperty("coach.editorial.sample");
        if (destination != null) {
            var report = new StringBuilder("### Exemples générés\n\n"
                    + "Échantillon produit par les générateurs avec des faits de test déterministes. "
                    + "Les exemples de récompenses représentent des carrières distinctes.\n\n");
            for (var article : articles) {
                report.append("**").append(article.category()).append(" · ").append(article.title())
                        .append("**\n\n").append(article.description()).append("\n\n");
            }
            Files.writeString(Path.of(destination), report, StandardCharsets.UTF_8);
        }
    }

    private NewArticle chronicle(int played, int scored, int conceded, int wins, int losses) {
        return ClubNewsEditorial.chronicle(match(played, scored, conceded), played,
                new ClubNewsEditorial.ChronicleContext("Coach FC", "Stade des Lions", "FC Valmont", scored, conceded,
                        wins, losses), Set::of, () -> Optional.of("Louis Leroy"));
    }

    private NewArticle comeback() {
        var decisive = new Moment(90, "Louis Leroy");
        return generator.generateMatchArticle(match(49, 3, 2),
                new MatchEditorialFacts(decisive, null, decisive, null, new Moment(62, "Malo Garnier"),
                        null, 1, 0, false));
    }

    private NewArticle award(String type, Winner winner, LocalDate period, LocalDate date) {
        return CompetitionAwardWriter.write("sample:" + type, type, period, date, winner,
                type.equals("ballon-or") ? List.of("1. " + winner.name() + " (" + winner.team() + ")",
                        "2. Hugo Perrin (AS Lormont)", "3. Léo Garnier (Stade Belval)") : List.of());
    }

    private MatchContext match(long id, int own, int rival) {
        return new MatchContext(id, DATE, "Coach FC", "FC Valmont", true, own, rival, null, null);
    }
}
