package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import com.malo.coach.calendar.CareerAwardService.Granted;
import com.malo.coach.calendar.CareerMatchPerformanceRepository.Match;
import com.malo.coach.calendar.CareerMatchPerformanceRepository.Performance;
import com.malo.coach.calendar.CareerMatchPerformanceRepository.Team;
import com.malo.coach.news.ClubNewsRepository;
import com.malo.coach.news.ClubNewsEditorial;
import com.malo.coach.news.CompetitionAwardWriter;
import com.malo.coach.news.ClubNewsRepository.Category;
import com.malo.coach.news.ClubNewsRepository.NewArticle;
import com.malo.coach.news.ClubNewsRepository.Score;
import org.springframework.stereotype.Component;

@Component
class CareerCompetitionJournal {

    private static final String LEAGUE = "PILOT_LEAGUE";

    private final ClubNewsRepository news;
    private final CareerCalendarRepository calendar;
    private final CareerSeasonReportRepository reports;
    private final CareerAwardService awards;
    private final CareerRivalTrendRepository trends;
    private final BallonOrSnapshotRepository snapshots;

    CareerCompetitionJournal(ClubNewsRepository news, CareerCalendarRepository calendar,
            CareerSeasonReportRepository reports, CareerAwardService awards,
            CareerRivalTrendRepository trends, BallonOrSnapshotRepository snapshots) {
        this.news = news;
        this.calendar = calendar;
        this.reports = reports;
        this.awards = awards;
        this.trends = trends;
        this.snapshots = snapshots;
    }

    void afterFixture(Match match, List<Performance> home, List<Performance> away) {
        publishRivalHighlights(match, home, away);
        if (match.isFinal()) {
            reports.findCupWinner(match.season()).filter(winner -> !winner.playerControlled())
                    .ifPresent(winner -> news.insert(match.club(), new NewArticle(
                            "season:" + match.season() + ":rival-cup", match.date(), Category.TROPHY,
                            winner.teamName() + " soulève la coupe nationale",
                            "La finale oppose " + match.home().name() + " à " + match.away().name()
                                    + ". " + winner.teamName() + " décroche le trophée." + penalties(match),
                            score(match))));
        }
    }

    void afterLeagueRound(Match match) {
        if (!LEAGUE.equals(match.code())) {
            return;
        }
        LocalDate start = calendar.findSeasonStart(match.club(), match.season());
        var progress = awards.leagueProgress(match, start);
        progress.grants().forEach(item -> publishAward(match.club(), item));
        if (progress.closed()) {
            publishLeagueReview(match, progress.lastDate());
        }
    }

    void publishBallonOr(long club, long season, LocalDate startsOn, LocalDate nextStart) {
        awards.nextSeason(season, startsOn, nextStart).forEach(item -> publishAward(club, item));
    }

    void publishInternationalBallonOr(long club, long season, LocalDate startsOn, LocalDate nextStart) {
        var snapshot = snapshots.find(club, season).snapshot();
        if (snapshot != null) {
            publishAward(club, new Granted(season, "ALL", "ballon-or", startsOn, nextStart,
                    List.of(snapshot.podium().getFirst().asCandidate())), List.of());
        }
    }

    private void publishLeagueReview(Match match, LocalDate date) {
        var standings = calendar.findPilotLeagueStandings(match.season());
        if (standings.isEmpty()) {
            return;
        }
        var champion = standings.getFirst();
        if (!champion.playerControlled()) {
            news.insert(match.club(), new NewArticle("season:" + match.season() + ":league-champion",
                    date, Category.TROPHY, champion.teamName() + " remporte le championnat",
                    champion.teamName() + " termine en tête avec " + champion.points() + " points et "
                            + champion.wins() + " victoires.", null));
        }
        standings.stream().filter(CareerLeagueStanding::playerControlled).findFirst().ifPresent(own -> {
            String description = ClubNewsEditorial.describe("league-verdict", match.season(),
                    own.teamName(), own.position(), own.points(), own.wins(), own.goalsFor());
            if (standings.size() >= 3) {
                description += " Le podium réunit " + standings.get(0).teamName() + ", "
                        + standings.get(1).teamName() + " et " + standings.get(2).teamName() + ".";
            }
            news.insert(match.club(), new NewArticle("season:" + match.season() + ":league-review",
                    date, Category.MATCH, "Le championnat a rendu son verdict", description, null));
        });
        if (champion.playerControlled()) {
            news.insert(match.club(), new NewArticle("season:" + match.season() + ":league-title", date,
                    Category.TROPHY, champion.teamName() + " champion national",
                    "Le classement définitif consacre le club avec " + champion.points() + " points.", null));
        }
    }

    private void publishAward(long club, Granted award) {
        var podium = new java.util.ArrayList<String>();
        if (award.type().equals("ballon-or")) {
            for (var player : award.ranking()) {
                podium.add((podium.size() + 1) + ". " + player.name() + " (" + player.team() + ")");
            }
        }
        publishAward(club, award, podium);
    }

    private void publishAward(long club, Granted award, List<String> podium) {
        var winner = award.winner();
        var figures = new CompetitionAwardWriter.Winner(winner.number(), winner.name(), winner.team(),
                winner.position(), winner.appearances(), winner.goals(), winner.cleanSheets(), winner.saves(),
                winner.cupAppearances(), winner.cupGoals());
        news.insert(club, CompetitionAwardWriter.write("season:" + award.season() + ":" + award.scope() + ":"
                + award.type() + ":" + award.period(), award.type(), award.period(), award.date(), figures, podium));
    }

    private void publishRivalHighlights(Match match, List<Performance> home, List<Performance> away) {
        if (home.isEmpty() && away.isEmpty()) {
            return;
        }
        var candidates = trends.findTrends(match);
        Highlight headline = null;
        for (var trend : candidates) {
            var team = trend.team() == match.home().id() ? match.home() : match.away();
            var players = team.id() == match.home().id() ? home : away;
            var player = players.stream().filter(p -> p.number() == trend.player()).findFirst().orElseThrow();
            var highlight = playerHighlight(match, team, player, trend);
            if (highlight != null && (headline == null || highlight.compareTo(headline) < 0)) {
                headline = highlight;
            }
        }
        if (headline == null && LEAGUE.equals(match.code())) {
            headline = trends.teamRuns(match).stream()
                    .map(run -> teamHighlight(match, run))
                    .filter(java.util.Objects::nonNull)
                    .min(Comparator.naturalOrder()).orElse(null);
        }
        if (headline != null) {
            news.insert(match.club(), new NewArticle("match:" + match.id() + ":rival-headline", match.date(),
                    headline.category(), headline.title(), headline.description(), score(match)));
        }
    }

    private Highlight teamHighlight(Match match, CareerRivalTrendRepository.TeamRun run) {
        var team = run.team() == match.home().id() ? match.home() : match.away();
        var opponent = run.team() == match.home().id() ? match.away() : match.home();
        if (run.wins() == 5 || run.unbeaten() == 8) {
            String series = run.wins() == 5 ? "cinq victoires consécutives" : "huit matchs sans défaite";
            return new Highlight(3, team.id(), 0, Category.RECORD, team.name() + " prolonge sa série",
                    "Le résultat porte la série de " + team.name() + " à " + series + " en championnat.");
        }
        int margin = opponent.goals() - team.goals();
        if (margin >= 4 && run.previousWins() >= 3) {
            return new Highlight(3, team.id(), 0, Category.PERFORMANCE, "Coup d’arrêt pour " + team.name(),
                    "Après " + run.previousWins() + " victoires de suite en championnat, " + team.name()
                            + " s’incline avec " + margin + " buts d’écart face à " + opponent.name() + ".");
        }
        return null;
    }

    private Highlight playerHighlight(Match match, Team team, Performance player, CareerRivalTrendRepository.Trend trend) {
        int goals = player.goals();
        if (goals > 0 && (trend.scoringRun() == 5 || trend.scoringRun() == 10)) {
            return headline(0, team, player, Category.RECORD, "enchaîne les buts",
                    "Il a marqué lors de " + trend.scoringRun() + " rencontres consécutives de son équipe.");
        }
        if (goals >= 3 || (goals >= 2 && match.isFinal())) {
            String beginning = trend.competitionGoals() == goals ? " Ce sont ses premiers buts recensés dans cette compétition." : "";
            String title = player.name() + " frappe " + goals + " fois";
            return new Highlight(1, team.id(), player.number(), Category.PERFORMANCE, title,
                    ClubNewsEditorial.describe("rival-scorer", match.id() ^ player.number(),
                            player.name(), team.name(), goals) + beginning);
        }
        var opponent = team.id() == match.home().id() ? match.away() : match.home();
        if (match.isFinal() && team.goals() - opponent.goals() == 1 && goals == 1 && trend.competitionGoals() == 1) {
            return headline(2, team, player, Category.PERFORMANCE, "ouvre son compteur en finale",
                    "Il inscrit son premier but recensé dans la compétition, lors d’une finale remportée par son équipe.");
        }
        if (LEAGUE.equals(match.code()) && goals > 0 && trend.competitionGoals() / 10 > (trend.competitionGoals() - goals) / 10) {
            return headline(2, team, player, Category.RECORD, "franchit un cap",
                    "Son compteur en championnat atteint " + trend.competitionGoals() + " buts cette saison.");
        }
        if (player.position().equals("G") && (trend.cleanRun() == 3 || trend.cleanRun() == 5)) {
            return headline(3, team, player, Category.PERFORMANCE, "garde la porte fermée",
                    "Avec lui dans les buts, " + team.name() + " enchaîne " + trend.cleanRun() + " matchs sans encaisser.");
        }
        return null;
    }

    private Highlight headline(int priority, Team team, Performance player, Category category, String title, String detail) {
        return new Highlight(priority, team.id(), player.number(), category, player.name() + " " + title,
                player.name() + " se distingue avec " + team.name() + ". " + detail);
    }

    private String penalties(Match match) {
        return match.home().penalties() == null ? "" : " La séance de tirs au but s’achève sur "
                + match.home().penalties() + "–" + match.away().penalties() + ".";
    }

    private Score score(Match match) {
        return new Score(match.home().name(), match.away().name(), match.home().goals(), match.away().goals());
    }

    private record Highlight(int priority, long team, long player, Category category, String title,
            String description) implements Comparable<Highlight> {
        @Override
        public int compareTo(Highlight other) {
            return Comparator.comparingInt(Highlight::priority).thenComparingLong(Highlight::team)
                    .thenComparingLong(Highlight::player).compare(this, other);
        }
    }
}
