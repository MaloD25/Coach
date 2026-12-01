package com.malo.coach.news;

import java.time.LocalDate;
import java.util.List;
import java.util.ArrayList;

import org.springframework.stereotype.Component;

import com.malo.coach.news.ClubNewsRepository.Category;
import com.malo.coach.news.ClubNewsRepository.NewArticle;
import com.malo.coach.news.ClubNewsRepository.Score;

@Component
public class ClubNewsGenerator {
    private static final List<Integer> GOAL_MILESTONES = List.of(50, 100, 250, 500, 1000, 2000, 5000);

    private static final List<Integer> WIN_MILESTONES = List.of(10, 25, 50, 100, 250, 500, 1000);

    private static final List<Integer> WIN_STREAK_MILESTONES = List.of(3, 5, 10);

    public NewArticle generateMatchArticle(MatchContext match) {

        String club = match.playerAtHome()
                ? match.homeTeam()
                : match.awayTeam();

        String opponent = match.playerAtHome()
                ? match.awayTeam()
                : match.homeTeam();

        int goalsFor = match.playerAtHome()
                ? match.homeGoals()
                : match.awayGoals();

        int goalsAgainst = match.playerAtHome()
                ? match.awayGoals()
                : match.homeGoals();

        int difference = goalsFor - goalsAgainst;

        String title;
        String topic;
        String penalties = "";

        if (match.homePenalties() != null
                && match.awayPenalties() != null) {

            int penaltiesFor = match.playerAtHome()
                    ? match.homePenalties()
                    : match.awayPenalties();

            int penaltiesAgainst = match.playerAtHome()
                    ? match.awayPenalties()
                    : match.homePenalties();

            topic = penaltiesFor > penaltiesAgainst ? "penalty-win" : "penalty-loss";
            title = penaltyTitle(match.fixtureId(), penaltiesFor, penaltiesAgainst);
            penalties = penaltiesFor + "-" + penaltiesAgainst;

        } else if (difference >= 4) {
            topic = "big-win";

            title = choose(match.fixtureId(), List.of(
                            "Une véritable démonstration !",
                            "Le club frappe un grand coup",
                            "Une victoire éclatante"));

        } else if (difference <= -4) {
            topic = "big-loss";

            title = choose(match.fixtureId(), List.of(
                            "Une journée à oublier",
                            "Une lourde défaite pour le club",
                            "Le club encaisse un sérieux revers"));

        } else if (goalsFor + goalsAgainst >= 6) {
            topic = "goalfest";

            title = choose(match.fixtureId(), List.of(
                            "Un festival de buts !",
                            "Une rencontre riche en buts",
                            "Les filets ont tremblé"));

        } else if (difference > 0) {
            topic = "win";

            title = choose(match.fixtureId(), List.of(
                            "Une victoire qui fait du bien",
                            "Le club retrouve le sourire",
                            "Mission accomplie pour le club"));

        } else if (difference < 0) {
            topic = "loss";

            title = choose(match.fixtureId(), List.of(
                            "Le club devra rebondir",
                            "Une défaite frustrante",
                            "Un résultat décevant"));

        } else if (goalsFor == 0) {
            topic = "blank";
            title = choose(match.fixtureId(), List.of("Les filets restent intacts", "Un zéro partout",
                            "Aucun but au tableau"));
        } else {
            topic = "draw";
            title = choose(match.fixtureId(), List.of(
                            "Les deux équipes se neutralisent",
                            "Pas de vainqueur aujourd'hui",
                            "Un match sans vainqueur"));

        }

        return new NewArticle(
                "match:" + match.fixtureId() + ":result",
                match.date(),
                Category.MATCH,
                title,
                ClubNewsEditorial.describe(topic, match.fixtureId(), club, opponent,
                        goalsFor + "-" + goalsAgainst, goalsFor + goalsAgainst,
                        difference > 0 ? club + " remporte la rencontre."
                                : difference < 0 ? club + " s'incline." : "La rencontre se termine sur un match nul.",
                        penalties) + matchDetails(match, goalsFor, goalsAgainst, difference),
                new Score(
                        match.homeTeam(),
                        match.awayTeam(),
                        match.homeGoals(),
                        match.awayGoals()));
    }

    private String matchDetails(MatchContext match, int goalsFor, int goalsAgainst, int difference) {
        if (goalsFor > 0 && goalsAgainst == 0) {
            return match.playerAtHome() ? " Le club garde sa cage inviolée à domicile."
                    : " Le club garde sa cage inviolée en déplacement.";
        }
        if (difference > 0) {
            return match.playerAtHome() ? " Le succès est acquis à domicile." : " Le club s’impose à l’extérieur.";
        }
        if (difference == -1) {
            return " Un seul but sépare les deux formations.";
        }
        return "";
    }

    public NewArticle generatePerformanceArticle(
            MatchContext match,
            long playerId,
            String playerName,
            long goals) {

        if (goals < 2) {
            throw new IllegalArgumentException(
                    "Une performance nécessite au moins deux buts.");
        }

        String opponent = match.playerAtHome()
                ? match.awayTeam()
                : match.homeTeam();

        long seed = match.fixtureId() + playerId;
        String topic;
        String title;

        if (goals == 2) {
            topic = "brace";

            title = choose(seed, List.of(
                            playerName + " voit double !",
                            "Un doublé pour " + playerName,
                            playerName + " frappe à deux reprises"));

        } else if (goals == 3) {
            topic = "hat-trick";

            title = choose(seed, List.of(
                            playerName + " voit triple !",
                            playerName + " s'offre un triplé",
                            "Trois buts pour " + playerName));

        } else if (goals == 4) {
            topic = "quadruple";

            title = choose(seed, List.of(
                            playerName + " en inscrit quatre !",
                            "Un quadruplé pour " + playerName,
                            playerName + " affole les compteurs"));

        } else {
            topic = "many-goals";

            title = choose(seed, List.of(
                            "Une soirée inoubliable pour " + playerName,
                            playerName + " enchaîne les buts !",
                            "Performance exceptionnelle de " + playerName));

        }

        return new NewArticle(
                "match:" + match.fixtureId()
                        + ":performance:" + playerId,
                match.date(),
                Category.PERFORMANCE,
                title,
                ClubNewsEditorial.describe(topic, seed, playerName, opponent, goals),
                null);
    }

    public List<NewArticle> generateRecordArticles(
            MatchContext match,
            long totalGoals,
            long totalWins,
            int winStreak) {

        List<NewArticle> articles = new ArrayList<>();

        String club = match.playerAtHome()
                ? match.homeTeam()
                : match.awayTeam();

        int goalsFor = match.playerAtHome()
                ? match.homeGoals()
                : match.awayGoals();

        int goalsAgainst = match.playerAtHome()
                ? match.awayGoals()
                : match.homeGoals();

        boolean won = goalsFor > goalsAgainst;

        long previousGoals = totalGoals - goalsFor;

        long previousWins = totalWins - (won ? 1 : 0);

        // Records de buts historiques.

        for (int milestone : GOAL_MILESTONES) {

            if (previousGoals < milestone
                    && totalGoals >= milestone) {

                articles.add(new NewArticle(
                        "record:goals:" + milestone,
                        match.date(),
                        Category.RECORD,

                        choose(match.fixtureId(), List.of(
                                "La barre des " + milestone
                                        + " buts franchie !",
                                milestone + " buts au compteur",
                                "Un nouveau cap pour " + club)),

                        ClubNewsEditorial.describe("record-goals", match.fixtureId(), club, milestone, totalGoals),

                        null));
            }
        }

        // Records de victoires historiques.

        for (int milestone : WIN_MILESTONES) {

            if (previousWins < milestone
                    && totalWins >= milestone) {

                articles.add(new NewArticle(
                        "record:wins:" + milestone,
                        match.date(),
                        Category.RECORD,

                        choose(match.fixtureId(), List.of(
                                milestone + " victoires au compteur",
                                "Une victoire historique pour " + club,
                                "Un nouveau record de victoires")),

                        ClubNewsEditorial.describe("record-wins", match.fixtureId(), club, milestone, totalWins),

                        null));
            }
        }

        // Séries de victoires consécutives.

        if (won && WIN_STREAK_MILESTONES.contains(winStreak)) {

            articles.add(new NewArticle(
                    "match:" + match.fixtureId()
                            + ":win-streak:" + winStreak,

                    match.date(),
                    Category.RECORD,

                    choose(match.fixtureId(), List.of(
                            "Mais qui arrêtera " + club + " ?",
                            club + " poursuit sur sa lancée",
                            winStreak + " victoires consécutives !")),

                    ClubNewsEditorial.describe("win-streak", match.fixtureId(), club, winStreak),

                    null));
        }

        return List.copyOf(articles);
    }

    private String penaltyTitle(
            long fixtureId,
            int penaltiesFor,
            int penaltiesAgainst) {

        if (penaltiesFor > penaltiesAgainst) {

            return choose(fixtureId, List.of(
                            "Le club garde son sang-froid",
                            "La victoire au bout du suspense",
                            "Le club triomphe aux tirs au but"));
        }

        return choose(fixtureId, List.of(
                        "Cruelle désillusion aux tirs au but",
                        "Le club s'arrête aux tirs au but",
                        "La séance tourne en faveur de l'adversaire"));
    }

    private String choose(
            long seed,
            List<String> variants) {

        return ClubNewsEditorial.choose(seed, variants);
    }

    public record MatchContext(
            long fixtureId,
            LocalDate date,
            String homeTeam,
            String awayTeam,
            boolean playerAtHome,
            int homeGoals,
            int awayGoals,
            Integer homePenalties,
            Integer awayPenalties) {
    }
}