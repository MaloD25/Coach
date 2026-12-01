package com.malo.coach.news;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import com.malo.coach.calendar.CareerMatch;
import com.malo.coach.calendar.CareerPlayerMatchStatsRepository;
import com.malo.coach.calendar.CareerSeasonReportRepository;
import com.malo.coach.calendar.ClubHistoryService;
import com.malo.coach.news.ClubNewsRepository.Category;
import com.malo.coach.news.ClubNewsRepository.NewArticle;
import org.springframework.stereotype.Component;

@Component
class ClubCompetitionNews {

    private static final String CUP = "NATIONAL_CUP";
    private static final int FINAL = 3;

    private final ClubHistoryService history;
    private final CareerSeasonReportRepository reports;
    private final CareerPlayerMatchStatsRepository stats;

    ClubCompetitionNews(ClubHistoryService history, CareerSeasonReportRepository reports,
            CareerPlayerMatchStatsRepository stats) {
        this.history = history;
        this.reports = reports;
        this.stats = stats;
    }

    boolean isCupFinal(CareerMatch match) {
        return CUP.equals(match.competitionCode()) && match.round() == FINAL;
    }

    String matchDetail(CareerMatch match, boolean scorerAlreadyMentioned) {
        if (!CUP.equals(match.competitionCode())) {
            return "";
        }
        int outcome = Integer.compare(match.homeGoals(), match.awayGoals());
        if (outcome == 0 && match.homePenalties() != null && match.awayPenalties() != null) {
            outcome = Integer.compare(match.homePenalties(), match.awayPenalties());
        }
        if (outcome == 0) {
            return "";
        }
        boolean won = match.playerAtHome() == (outcome > 0);
        String decisiveScorer = won && !scorerAlreadyMentioned ? decisiveScorer(match) : "";
        if (isCupFinal(match)) {
            return won ? " Le club remporte la finale de la coupe nationale." + decisiveScorer
                    : " Le parcours du club s’achève en finale de la coupe nationale.";
        }
        if (!won) {
            return " Le club est éliminé de la coupe nationale.";
        }
        return (match.round() == FINAL - 1 ? " Le club se qualifie pour la finale de la coupe nationale."
                : " Le club accède au tour suivant de la coupe nationale.") + decisiveScorer;
    }

    private String decisiveScorer(CareerMatch match) {
        int ownGoals = match.playerAtHome() ? match.homeGoals() : match.awayGoals();
        int otherGoals = match.playerAtHome() ? match.awayGoals() : match.homeGoals();
        if (ownGoals - otherGoals != 1) {
            return "";
        }
        var scorers = stats.findMatchScorers(match.matchId());
        if (scorers.size() == 1 && scorers.getFirst().goals() == ownGoals) {
            return " " + scorers.getFirst().playerName() + " est l’auteur de tous les buts du club.";
        }
        return "";
    }

    List<NewArticle> publishable(long clubId, long seasonId, LocalDate startsOn,
            CareerMatch match, LocalDate seasonEnd) {
        var articles = new ArrayList<NewArticle>();
        String key = "season:" + seasonId;
        String club = match.playerAtHome() ? match.homeTeam() : match.awayTeam();
        boolean cupFinal = isCupFinal(match);
        boolean wonCup = (cupFinal || seasonEnd != null) && reports.findCupWinner(seasonId)
                .map(CareerSeasonReportRepository.CupWinner::playerControlled)
                .orElse(false);
        if (cupFinal && wonCup) {
            articles.add(new NewArticle(key + ":national-cup", match.scheduledOn(), Category.TROPHY,
                    club + " soulève la coupe nationale",
                    ClubNewsEditorial.describe("cup", seasonId, club)
                            + trophyHistory(clubId, startsOn), null));
        }
        if (seasonEnd != null) {
            history.findOfficialLeagueStanding(seasonId).ifPresent(standing -> {
                if (standing.position() == 1) {
                    articles.add(new NewArticle(key + ":league-title", seasonEnd, Category.TROPHY,
                            club + " champion national",
                            ClubNewsEditorial.describe("league", seasonId, club, standing.points())
                                    + (wonCup ? "" : trophyHistory(clubId, startsOn)), null));
                    if (wonCup) {
                        articles.add(new NewArticle(key + ":double", seasonEnd, Category.TROPHY,
                                "Un doublé pour " + club,
                                ClubNewsEditorial.describe("double", seasonId, club), null));
                    }
                } else {
                    articles.add(new NewArticle(key + ":league-review", seasonEnd, Category.MATCH,
                            "Le classement final de " + club,
                            "Le club termine au rang " + standing.position() + " avec " + standing.points()
                                    + " points et " + standing.wins() + " victoires en championnat.", null));
                }
            });
        }
        return articles;
    }

    private String trophyHistory(long clubId, LocalDate startsOn) {
        var previous = history.findLatestTrophySeasonBefore(clubId, startsOn);
        if (previous.isEmpty()) {
            return " C’est le premier trophée de l’histoire du club.";
        }
        long seasonsWithoutTrophy = ChronoUnit.YEARS.between(previous.orElseThrow(), startsOn) - 1;
        return seasonsWithoutTrophy >= 2
                ? " Le club renoue avec les titres après " + seasonsWithoutTrophy + " saisons sans trophée."
                : "";
    }
}
