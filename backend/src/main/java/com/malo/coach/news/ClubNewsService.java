package com.malo.coach.news;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import com.malo.coach.calendar.CareerCalendarRepository;
import com.malo.coach.club.ClubRepository;
import com.malo.coach.news.ClubMatchHistory.Result;
import com.malo.coach.news.ClubNewsGenerator.MatchContext;
import com.malo.coach.news.ClubNewsRepository.NewArticle;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ClubNewsService {

    private static final LocalDate CAREER_START = LocalDate.of(1, 1, 1);

    private final ClubRepository clubs;
    private final CareerCalendarRepository calendar;
    private final ClubNewsRepository news;
    private final ClubNewsGenerator generator;
    private final ClubMatchHistory history;
    private final ClubCompetitionNews competitions;

    public ClubNewsService(ClubRepository clubs, CareerCalendarRepository calendar,
            ClubNewsRepository news, ClubNewsGenerator generator, ClubMatchHistory history,
            ClubCompetitionNews competitions) {
        this.clubs = clubs;
        this.calendar = calendar;
        this.news = news;
        this.generator = generator;
        this.history = history;
        this.competitions = competitions;
    }

    public void publishMatchResult(String ownerEmail, long seasonId, long matchId) {
        publishMatchResult(ownerEmail, seasonId, matchId, List.of());
    }

    public void publishMatchResult(String ownerEmail, long seasonId, long matchId, List<String> matchFacts) {
        long clubId = clubs.findByOwner_Email(ownerEmail)
                .orElseThrow(() -> new IllegalStateException("Club introuvable."))
                .getId();
        var match = calendar.findCompletedPlayerMatch(clubId, seasonId, matchId)
                .orElseThrow(() -> new IllegalStateException("Le résultat du match est indisponible."));
        var context = new MatchContext(matchId, match.scheduledOn(), match.homeTeam(), match.awayTeam(),
                match.playerAtHome(), match.homeGoals(), match.awayGoals(), match.homePenalties(), match.awayPenalties());
        var article = generator.generateMatchArticle(context);
        String description = article.description() + competitions.matchDetail(match);
        if (!matchFacts.isEmpty()) {
            description += " " + String.join(" ", matchFacts);
        }
        if (!news.insert(clubId, new NewArticle(article.eventKey(), article.date(), article.category(),
                article.title(), description, article.score()))) {
            return;
        }

        int scored = match.playerAtHome() ? match.homeGoals() : match.awayGoals();
        int conceded = match.playerAtHome() ? match.awayGoals() : match.homeGoals();
        var current = new Result(scored, conceded);
        var before = history.before(clubId, context.date(), matchId);
        var recent = history.recentBefore(clubId, context.date(), matchId);
        long played = before.played() + 1;
        if (ClubNewsEditorial.hasChronicle(played)) {
            news.insert(clubId, ClubNewsEditorial.chronicle(context, played));
        }

        if (scored > 0) {
            publishPerformances(clubId, context, before.played());
        }

        int winStreak = current.won() ? 1 + (int) recent.stream().takeWhile(Result::won).count() : 0;
        for (var record : generator.generateRecordArticles(context, before.goals() + scored,
                before.wins() + (current.won() ? 1 : 0), winStreak)) {
            news.insert(clubId, record);
        }
        for (var record : ClubCollectiveNews.generate(context, current, before, recent)) {
            news.insert(clubId, record);
        }

        var next = calendar.findFirstPlayerMatch(seasonId);
        boolean latest = calendar.isLatestCompletedPlayerMatch(clubId, context.date(), matchId);
        boolean closesSeason = latest && next.isEmpty() && calendar.isSeasonCompleted(seasonId);
        LocalDate seasonEnd = closesSeason ? calendar.findSeasonLastPlayedDate(seasonId) : null;
        if (latest) {
            publishAwards(clubId, seasonId, context, next.map(m -> m.scheduledOn()).orElse(null), seasonEnd);
        }
        if (latest && (competitions.isCupFinal(match) || closesSeason)) {
            var startsOn = calendar.findSeasonStart(clubId, seasonId);
            for (var competition : competitions.publishable(clubId, seasonId, startsOn, match, seasonEnd)) {
                news.insert(clubId, competition);
            }
        }
    }

    private void publishPerformances(long clubId, MatchContext match, long previousMatches) {
        var standings = history.scorers(clubId, CAREER_START, match.date(), match.fixtureId());
        for (var scorer : standings) {
            if (scorer.currentGoals() >= 2) {
                news.insert(clubId, generator.generatePerformanceArticle(
                        match, scorer.id(), scorer.name(), scorer.currentGoals()));
            }
        }
        List<Long> lastThree = previousMatches < 3 ? List.of()
                : history.scoringStreaks(clubId, match.date(), match.fixtureId(), 3);
        List<Long> lastFour = previousMatches < 4 ? List.of()
                : history.scoringStreaks(clubId, match.date(), match.fixtureId(), 4);
        for (var record : ClubPlayerNews.records(match, standings, lastThree, lastFour)) {
            news.insert(clubId, record);
        }
    }

    private void publishAwards(long clubId, long seasonId, MatchContext match,
            LocalDate next, LocalDate seasonEnd) {
        YearMonth month = YearMonth.from(match.date());
        if (next == null || YearMonth.from(next).isAfter(month)) {
            var monthly = history.scorers(clubId, month.atDay(1), match.date(), match.fixtureId());
            if (!monthly.isEmpty() && monthly.getFirst().goals() >= 2) {
                news.insert(clubId, ClubPlayerNews.award("award:month:" + month, match.date(),
                        "Joueur du mois du club", monthly));
            }
        }
        if (seasonEnd != null) {
            var season = calendar.findSeasonStart(clubId, seasonId);
            var scorers = history.scorers(clubId, season, match.date(), match.fixtureId());
            for (var award : ClubPlayerNews.seasonAwards(seasonId, seasonEnd, scorers)) {
                news.insert(clubId, award);
            }
        }
    }
}
