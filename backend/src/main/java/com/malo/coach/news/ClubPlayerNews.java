package com.malo.coach.news;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.malo.coach.news.ClubMatchHistory.Scorer;
import com.malo.coach.news.ClubNewsGenerator.MatchContext;
import com.malo.coach.news.ClubNewsRepository.Category;
import com.malo.coach.news.ClubNewsRepository.NewArticle;

final class ClubPlayerNews {

    private static final List<Integer> GOAL_THRESHOLDS = List.of(10, 25, 50, 100, 150, 200);

    private ClubPlayerNews() {
    }

    static List<NewArticle> records(MatchContext match, List<Scorer> standings,
            List<Long> lastThree, List<Long> lastFour) {
        long previousRecord = standings.stream().mapToLong(Scorer::previousGoals).max().orElse(0);
        long previousLeaders = standings.stream().filter(s -> s.previousGoals() == previousRecord).count();
        long currentRecord = standings.stream().mapToLong(Scorer::goals).max().orElse(0);
        boolean uniqueLeader = standings.stream().filter(s -> s.goals() == currentRecord).count() == 1;
        var articles = new ArrayList<NewArticle>();
        for (var scorer : standings) {
            if (scorer.currentGoals() == 0) {
                continue;
            }
            String name = scorer.name();
            String key = "record:player:" + scorer.id();
            if (scorer.previousGoals() == 0) {
                articles.add(new NewArticle(key + ":first-goal", match.date(), Category.RECORD,
                        "Premier but recensé de " + name,
                        name + " inscrit son premier but recensé sous les couleurs du club.", null));
            }
            for (int threshold : GOAL_THRESHOLDS) {
                if (scorer.previousGoals() < threshold && scorer.goals() >= threshold) {
                    articles.add(goalMilestone(match.date(), scorer, threshold));
                }
            }
            if (uniqueLeader && scorer.goals() == currentRecord && previousRecord > 0 && currentRecord > previousRecord
                    && (previousRecord > scorer.previousGoals() || previousLeaders > 1)) {
                articles.add(new NewArticle("match:" + match.fixtureId() + ":top-scorer:" + scorer.id(),
                        match.date(), Category.RECORD, name + " prend la tête des buteurs historiques",
                        "Avec " + currentRecord + " buts, " + name + " dépasse l’ancien meilleur total de "
                                + previousRecord + " buts.", null));
            }
            if (lastThree.contains(scorer.id()) && !lastFour.contains(scorer.id())) {
                articles.add(new NewArticle("match:" + match.fixtureId() + ":scoring-run:" + scorer.id(),
                        match.date(), Category.PERFORMANCE, name + " enchaîne",
                        name + " a marqué lors de quatre rencontres consécutives du club.", null));
            }
        }
        return articles;
    }

    private static NewArticle goalMilestone(LocalDate date, Scorer scorer, int threshold) {
        return new NewArticle("record:player:" + scorer.id() + ":goals:" + threshold,
                date, Category.RECORD, scorer.name() + " franchit le cap des " + threshold + " buts",
                "Le compteur de " + scorer.name() + " atteint " + scorer.goals() + " buts pour le club.", null);
    }

    static List<NewArticle> seasonAwards(long seasonId, LocalDate date, List<Scorer> standings) {
        if (standings.isEmpty()) {
            return List.of();
        }
        var topScorer = standings.getFirst();
        var playerOfSeason = standings.stream().filter(s -> s.scoringWins() >= 3)
                .sorted(Comparator.comparingLong(Scorer::scoringWins).reversed()
                        .thenComparing(Comparator.comparingLong(Scorer::goals).reversed())
                        .thenComparingLong(Scorer::id))
                .findFirst();
        String key = "season:" + seasonId;
        String scoringTitle = "Meilleur buteur du club de la saison";
        String scoringText = topScorer.name() + " termine en tête avec " + SportsFrench.goals(topScorer.goals()) + ".";
        if (playerOfSeason.isEmpty()) {
            return List.of(award(key + ":top-scorer", date, scoringTitle, topScorer, scoringText));
        }

        var winner = playerOfSeason.orElseThrow();
        String seasonText = winner.name() + " a marqué lors de " + winner.scoringWins()
                + " victoires du club pendant la saison.";
        if (winner.id() == topScorer.id()) {
            return List.of(award(key + ":top-scorer", date, "Joueur et meilleur buteur du club de la saison",
                    winner, scoringText + " " + seasonText));
        }
        return List.of(award(key + ":top-scorer", date, scoringTitle, topScorer, scoringText),
                award(key + ":player-of-season", date, "Joueur du club de la saison", winner, seasonText));
    }

    static NewArticle award(String key, LocalDate date, String distinction, List<Scorer> standings) {
        var winner = standings.getFirst();
        return award(key, date, distinction, winner,
                winner.name() + " termine en tête avec " + SportsFrench.goals(winner.goals()) + ".");
    }

    private static NewArticle award(String key, LocalDate date, String distinction, Scorer winner, String reason) {
        return new NewArticle(key, date, Category.AWARD, distinction + " — " + winner.name(),
                ClubNewsEditorial.describe("award", date.toEpochDay() ^ winner.id(), winner.name(), reason), null);
    }
}
