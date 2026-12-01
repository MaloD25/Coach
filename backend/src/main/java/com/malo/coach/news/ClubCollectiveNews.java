package com.malo.coach.news;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.malo.coach.news.ClubMatchHistory.Result;
import com.malo.coach.news.ClubMatchHistory.Totals;
import com.malo.coach.news.ClubNewsGenerator.MatchContext;
import com.malo.coach.news.ClubNewsRepository.Category;
import com.malo.coach.news.ClubNewsRepository.NewArticle;

final class ClubCollectiveNews {

    private static final List<Streak> STREAKS = List.of(
            new Streak("unbeaten", List.of(6, 12), r -> r.scored() >= r.conceded(), "matchs sans défaite"),
            new Streak("losses", List.of(3, 6), r -> r.scored() < r.conceded(), "défaites de suite"),
            new Streak("winless", List.of(5, 10), r -> !r.won(), "matchs sans victoire"),
            new Streak("clean-sheets", List.of(4, 8), r -> r.conceded() == 0, "matchs sans encaisser"),
            new Streak("scoring", List.of(6, 12), r -> r.scored() > 0, "matchs de suite en marquant"));

    private ClubCollectiveNews() {
    }

    static List<NewArticle> generate(MatchContext match, Result current, Totals before, List<Result> recent) {
        var articles = new ArrayList<NewArticle>();
        String key = "match:" + match.fixtureId();
        int margin = current.scored() - current.conceded();
        int total = current.scored() + current.conceded();
        if (before.bestWin() != null && margin > before.bestWin()) {
            articles.add(record(match, key + ":best-win", "La plus large victoire du club",
                    "Le club porte son record à " + margin + " buts d’écart."));
        }
        if (before.worstLoss() != null && -margin > before.worstLoss()) {
            articles.add(record(match, key + ":worst-loss", "Le plus lourd revers du club",
                    "Jamais le club n’avait perdu par " + (-margin) + " buts d’écart."));
        }
        if (before.mostGoals() != null && total >= 6 && total > before.mostGoals()) {
            articles.add(record(match, key + ":most-goals", "Un record de buts en un seul match",
                    "Les deux équipes ont inscrit " + total + " buts, un sommet dans l’histoire du club."));
        }
        long played = before.played() + 1;
        if (played == 25 || played == 50 || played % 100 == 0) {
            articles.add(record(match, "record:played:" + played, played + " matchs au compteur",
                    "Le club a disputé sa " + played + "e rencontre officielle."));
        }
        for (var streak : STREAKS) {
            long length = Stream.concat(Stream.of(current), recent.stream()).takeWhile(streak.condition()).count();
            if (streak.thresholds().contains((int) length)) {
                articles.add(record(match, key + ":streak:" + streak.key() + ":" + length,
                        length + " " + streak.label(),
                        ClubNewsEditorial.describe("streak", match.fixtureId(), length + " " + streak.label())));
            }
        }
        return articles;
    }

    private static NewArticle record(MatchContext match, String key, String title, String description) {
        return new NewArticle(key, match.date(), Category.RECORD, title, description, null);
    }

    private record Streak(String key, List<Integer> thresholds, Predicate<Result> condition, String label) {
    }
}
