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

        ArticleText text;

        if (match.homePenalties() != null
                && match.awayPenalties() != null) {

            int penaltiesFor = match.playerAtHome()
                    ? match.homePenalties()
                    : match.awayPenalties();

            int penaltiesAgainst = match.playerAtHome()
                    ? match.awayPenalties()
                    : match.homePenalties();

            text = penaltyResult(
                    match.fixtureId(),
                    club,
                    opponent,
                    penaltiesFor,
                    penaltiesAgainst);

        } else if (difference >= 4) {

            text = new ArticleText(
                    choose(match.fixtureId(), List.of(
                            "Une véritable démonstration !",
                            "Le club frappe un grand coup",
                            "Une victoire éclatante")),
                    club + " s'impose largement face à "
                            + opponent + " sur le score de "
                            + goalsFor + "-" + goalsAgainst
                            + ". Un résultat marquant pour le club.");

        } else if (difference <= -4) {

            text = new ArticleText(
                    choose(match.fixtureId(), List.of(
                            "Une journée à oublier",
                            "Une lourde défaite pour le club",
                            "Le club encaisse un sérieux revers")),
                    club + " s'incline lourdement face à "
                            + opponent + " sur le score de "
                            + goalsFor + "-" + goalsAgainst
                            + ". Il faudra rebondir lors du prochain match.");

        } else if (goalsFor + goalsAgainst >= 6) {

            String outcome = difference > 0
                    ? " remporte finalement la rencontre."
                    : difference < 0
                            ? " s'incline finalement."
                            : " termine la rencontre sur un match nul.";

            text = new ArticleText(
                    choose(match.fixtureId(), List.of(
                            "Un festival de buts !",
                            "Une rencontre riche en buts",
                            "Les filets ont tremblé")),
                    (goalsFor + goalsAgainst)
                            + " buts ont été inscrits lors du match face à "
                            + opponent + ". "
                            + club + outcome);

        } else if (difference > 0) {

            text = new ArticleText(
                    choose(match.fixtureId(), List.of(
                            "Une victoire qui fait du bien",
                            "Le club retrouve le sourire",
                            "Mission accomplie pour le club")),
                    club + " remporte sa rencontre face à "
                            + opponent + " sur le score de "
                            + goalsFor + "-" + goalsAgainst
                            + ".");

        } else if (difference < 0) {

            text = new ArticleText(
                    choose(match.fixtureId(), List.of(
                            "Le club devra rebondir",
                            "Une défaite frustrante",
                            "Un résultat décevant")),
                    club + " s'incline face à "
                            + opponent + " sur le score de "
                            + goalsFor + "-" + goalsAgainst
                            + ". Le prochain match sera l'occasion de réagir.");

        } else {

            text = new ArticleText(
                    choose(match.fixtureId(), List.of(
                            "Les deux équipes se neutralisent",
                            "Pas de vainqueur aujourd'hui",
                            "Un match sans vainqueur")),
                    club + " et " + opponent
                            + " se quittent sur un score de "
                            + goalsFor + "-" + goalsAgainst
                            + ".");

        }

        return new NewArticle(
                "match:" + match.fixtureId() + ":result",
                match.date(),
                Category.MATCH,
                text.title(),
                text.description(),
                new Score(
                        match.homeTeam(),
                        match.awayTeam(),
                        match.homeGoals(),
                        match.awayGoals()));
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

        ArticleText text;

        if (goals == 2) {

            text = new ArticleText(
                    choose(seed, List.of(
                            playerName + " voit double !",
                            "Un doublé pour " + playerName,
                            playerName + " frappe à deux reprises")),

                    playerName + " s'offre un doublé face à "
                            + opponent
                            + ". Une belle performance individuelle.");

        } else if (goals == 3) {

            text = new ArticleText(
                    choose(seed, List.of(
                            playerName + " voit triple !",
                            playerName + " s'offre un triplé",
                            "Trois buts pour " + playerName)),

                    "Avec trois buts inscrits face à "
                            + opponent + ", "
                            + playerName
                            + " signe une performance remarquable.");

        } else if (goals == 4) {

            text = new ArticleText(
                    choose(seed, List.of(
                            playerName + " en inscrit quatre !",
                            "Un quadruplé pour " + playerName,
                            playerName + " affole les compteurs")),

                    playerName + " a inscrit quatre buts face à "
                            + opponent
                            + ". Une rencontre exceptionnelle.");

        } else {

            text = new ArticleText(
                    choose(seed, List.of(
                            "Une soirée inoubliable pour " + playerName,
                            playerName + " enchaîne les buts !",
                            "Performance exceptionnelle de " + playerName)),

                    playerName + " a inscrit "
                            + goals + " buts face à "
                            + opponent
                            + ". Une performance exceptionnelle !");

        }

        return new NewArticle(
                "match:" + match.fixtureId()
                        + ":performance:" + playerId,
                match.date(),
                Category.PERFORMANCE,
                text.title(),
                text.description(),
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

                        club + " vient de franchir le cap des "
                                + milestone
                                + " buts inscrits depuis sa création.",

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

                        club + " vient de franchir le cap des "
                                + milestone
                                + " victoires depuis sa création.",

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

                    club + " enchaîne "
                            + winStreak
                            + " victoires consécutives, "
                            + "toutes compétitions confondues.",

                    null));
        }

        return List.copyOf(articles);
    }

    private ArticleText penaltyResult(
            long fixtureId,
            String club,
            String opponent,
            int penaltiesFor,
            int penaltiesAgainst) {

        if (penaltiesFor > penaltiesAgainst) {

            return new ArticleText(
                    choose(fixtureId, List.of(
                            "Le club garde son sang-froid",
                            "La victoire au bout du suspense",
                            "Le club triomphe aux tirs au but")),
                    club + " remporte son duel face à "
                            + opponent
                            + " après une séance de tirs au but conclue "
                            + penaltiesFor + "-" + penaltiesAgainst
                            + ".");
        }

        return new ArticleText(
                choose(fixtureId, List.of(
                        "Cruelle désillusion aux tirs au but",
                        "Le club s'arrête aux tirs au but",
                        "La séance tourne en faveur de l'adversaire")),
                club + " s'incline face à "
                        + opponent
                        + " lors de la séance de tirs au but, "
                        + penaltiesFor + "-" + penaltiesAgainst
                        + ".");
    }

    private String choose(
            long seed,
            List<String> variants) {

        return variants.get(
                Math.floorMod(seed, variants.size()));
    }

    private record ArticleText(
            String title,
            String description) {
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