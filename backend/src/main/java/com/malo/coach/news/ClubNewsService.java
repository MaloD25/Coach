package com.malo.coach.news;

import com.malo.coach.calendar.CareerCalendarRepository;
import com.malo.coach.calendar.CareerPlayerMatchStatsRepository;
import com.malo.coach.calendar.ClubHistoryRepository;
import com.malo.coach.club.ClubRepository;
import com.malo.coach.news.ClubNewsGenerator.MatchContext;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClubNewsService {

    private final ClubRepository clubs;
    private final CareerCalendarRepository calendar;
    private final ClubNewsRepository news;
    private final ClubNewsGenerator generator;
    private final CareerPlayerMatchStatsRepository playerStats;
    private final ClubHistoryRepository history;

    public ClubNewsService(
            ClubRepository clubs,
            CareerCalendarRepository calendar,
            ClubNewsRepository news,
            ClubNewsGenerator generator,
            CareerPlayerMatchStatsRepository playerStats,
            ClubHistoryRepository history) {

        this.clubs = clubs;
        this.calendar = calendar;
        this.news = news;
        this.generator = generator;
        this.playerStats = playerStats;
        this.history = history;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void publishMatchResult(
            String ownerEmail,
            long seasonId,
            long matchId) {

        var club = clubs.findByOwner_Email(ownerEmail)
                .orElseThrow(() -> new IllegalStateException(
                        "Club introuvable."));

        var match = calendar.findCompletedPlayerMatch(
                club.getId(),
                seasonId,
                matchId)
                .orElseThrow(() -> new IllegalStateException(
                        "Le résultat du match est indisponible."));

        var context = new MatchContext(
                match.matchId(),
                match.scheduledOn(),
                match.homeTeam(),
                match.awayTeam(),
                match.playerAtHome(),
                match.homeGoals(),
                match.awayGoals(),
                match.homePenalties(),
                match.awayPenalties());

        // Résultat du match.

        var article =
                generator.generateMatchArticle(context);

        news.insert(club.getId(), article);

        // Performances individuelles.

        publishPerformances(
                club.getId(),
                context);

        // Records historiques et séries.

        publishRecords(
                club.getId(),
                context);
    }

    private void publishPerformances(
            long clubId,
            MatchContext match) {

        var scorers = playerStats.findMatchScorers(
                match.fixtureId());

        for (var scorer : scorers) {

            if (scorer.goals() < 2) {
                continue;
            }

            var article =
                    generator.generatePerformanceArticle(
                            match,
                            scorer.playerId(),
                            scorer.playerName(),
                            scorer.goals());

            news.insert(clubId, article);
        }
    }

    private void publishRecords(
            long clubId,
            MatchContext match) {

        var stats = history.findHistoryStats(clubId);

        int winStreak = (int) history
                .findRecentMatchWins(clubId)
                .stream()
                .takeWhile(Boolean::booleanValue)
                .count();

        var articles = generator.generateRecordArticles(
                match,
                stats.goalsFor(),
                stats.wins(),
                winStreak);

        for (var article : articles) {

            news.insert(clubId, article);
        }
    }
}