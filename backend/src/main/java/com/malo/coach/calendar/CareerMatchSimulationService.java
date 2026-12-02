package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.malo.coach.club.ClubRepository;
import com.malo.coach.club.ClubTeamStrengthService;
import com.malo.coach.news.ClubNewsService;
import com.malo.coach.news.MatchEditorialFacts;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CareerMatchSimulationService {

    private static final int PILOT_FIXTURES_PER_ROUND = 4;

    private final ClubRepository clubs;
    private final CareerCalendarRepository calendar;
    private final NationalCupRoundService cupRounds;
    private final CareerMatchPerformanceService performances;
    private final ClubTeamStrengthService teamStrength;
    private final CareerSupporterService supporters;
    private final CareerEconomyService economy;
    private final CareerSeasonReportRepository reports;

    private final MatchScoreSimulator scoreSimulator = new MatchScoreSimulator();
    private final ClubNewsService news;

    public CareerMatchSimulationService(
            ClubRepository clubs,
            CareerCalendarRepository calendar,
            NationalCupRoundService cupRounds,
            CareerMatchPerformanceService performances,
            ClubTeamStrengthService teamStrength,
            ClubNewsService news,
            CareerSupporterService supporters,
            CareerEconomyService economy,
            CareerSeasonReportRepository reports) {

        this.clubs = clubs;
        this.calendar = calendar;
        this.cupRounds = cupRounds;
        this.performances = performances;
        this.teamStrength = teamStrength;
        this.news = news;
        this.supporters = supporters;
        this.economy = economy;
        this.reports = reports;
    }

    @Transactional
    public MatchResult playMatch(String ownerEmail, long matchId) {
        return settleMatch(ownerEmail, matchId, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    MatchResult saveLiveResult(String ownerEmail, long matchId, LiveMatchSessionService.Kickoff kickoff,
            LiveMatchEngine.State state) {
        if (kickoff.fixture().matchId() != matchId) {
            throw new IllegalStateException("Le coup d'envoi ne correspond pas au match à valider.");
        }
        if (!state.finished()) {
            throw new MatchNotPlayableException("Le match en direct n'est pas encore terminé.");
        }
        return settleMatch(ownerEmail, matchId, new CompletedLiveMatch(kickoff, state));
    }

    private MatchResult settleMatch(String ownerEmail, long matchId, CompletedLiveMatch live) {
        var liveScore = live == null ? null : new CareerFixtureScore(matchId,
                live.state().homeGoals(), live.state().awayGoals());
        var club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                .orElseThrow(MatchNotFoundException::new);

        var fixture = calendar.findPlayablePlayerFixture(club.getId(), matchId)
                .orElseThrow(MatchNotFoundException::new);

        if (fixture.homeGoals() != null) {
            if (liveScore != null && (fixture.homeGoals() != liveScore.homeGoals()
                    || fixture.awayGoals() != liveScore.awayGoals())) {
                throw new MatchNotPlayableException(
                        "Le match est déjà enregistré avec un autre score.");
            }

            return toResult(matchId, fixture);
        }

        var nextMatch = calendar.findFirstPlayerMatch(fixture.seasonId())
                .filter(next -> next.matchId() == matchId)
                .orElseThrow(MatchNotPlayableException::new);

        boolean upset = false;
        switch (fixture.competitionCode()) {
            case "PILOT_LEAGUE" ->
                upset = playLeagueRound(ownerEmail, fixture, liveScore);
            case "NATIONAL_CUP" -> {
                if (liveScore == null) {
                    cupRounds.playRound(ownerEmail, fixture.competitionId(), fixture.round());
                } else {
                    cupRounds.playRound(ownerEmail, fixture.competitionId(), fixture.round(), liveScore);
                }
            }
            default -> throw new IllegalStateException("Compétition non prise en charge.");
        }

        advanceNeutralCupRounds(ownerEmail, fixture.seasonId(), nextMatch.scheduledOn());

        var official = calendar.findPlayablePlayerFixture(
                club.getId(), matchId)
                .filter(played -> played.homeGoals() != null
                        && played.awayGoals() != null)
                .orElseThrow(() -> new IllegalStateException(
                        "Le résultat du match est introuvable."));

        var sportingResult = sportingResult(matchId, official);
        supporters.afterMatch(club, sportingResult);
        economy.afterMatch(club, sportingResult);
        if (live != null) {
            performances.recordLive(matchId, live.kickoff(), live.state());
        }
        var facts = live == null ? MatchEditorialFacts.quick(upset)
                : LiveMatchNewsFacts.fromMatch(live.kickoff(), live.state());
        news.publishMatchResult(ownerEmail, fixture.seasonId(), matchId, facts);

        return toResult(matchId, official);

    }

    private OfficialCareerResult sportingResult(long fixtureId, CareerCalendarRepository.PlayableFixture fixture) {
        boolean atHome = fixture.playerAtHome();
        var outcome = OfficialCareerResult.Outcome.fromScore(
                atHome ? fixture.homeGoals() : fixture.awayGoals(),
                atHome ? fixture.awayGoals() : fixture.homeGoals(),
                atHome ? fixture.homePenalties() : fixture.awayPenalties(),
                atHome ? fixture.awayPenalties() : fixture.homePenalties());
        boolean wonTitle = switch (fixture.competitionCode()) {
            case "PILOT_LEAGUE" -> calendar.isCompetitionCompleted(fixture.competitionId())
                    && calendar.findPilotLeagueStandings(fixture.seasonId()).stream().findFirst()
                            .filter(CareerLeagueStanding::playerControlled).isPresent();
            case "NATIONAL_CUP" -> fixture.round() == 3 && reports.findCupWinner(fixture.seasonId())
                    .filter(CareerSeasonReportRepository.CupWinner::playerControlled).isPresent();
            default -> false;
        };
        return new OfficialCareerResult(fixtureId, fixture.competitionId(), fixture.competitionCode(),
                fixture.opponentName(), outcome, wonTitle);
    }

    private boolean playLeagueRound(
            String ownerEmail,
            CareerCalendarRepository.PlayableFixture fixture,
            CareerFixtureScore liveScore) {

        // Récupérer les quatre rencontres de la journée.
        var matches = calendar.findRoundMatches(
                fixture.seasonId(),
                fixture.competitionId(),
                fixture.round());

        if (matches.size() != PILOT_FIXTURES_PER_ROUND) {
            throw new IllegalStateException(
                    "La journée pilote est incomplète.");
        }

        // Une journée doit contenir exactement un match
        // impliquant le club du joueur.
        long playerMatches = matches.stream()
                .filter(match -> match.homePlayerControlled()
                        || match.awayPlayerControlled())
                .count();

        if (playerMatches != 1) {
            throw new IllegalStateException(
                    "La journée doit contenir un match du joueur.");
        }

        // En direct, vérifier que le score transmis correspond
        // bien à la rencontre du joueur.
        if (liveScore != null && matches.stream()
                .noneMatch(match -> match.fixtureId() == liveScore.fixtureId()
                        && (match.homePlayerControlled()
                                || match.awayPlayerControlled()))) {

            throw new IllegalStateException(
                    "Le score du direct ne correspond pas au match du joueur.");
        }

        // Pour un match rapide, calculer la puissance
        // à partir de la véritable composition enregistrée.
        // En direct, le score du joueur est déjà connu.
        var ownLineup = liveScore == null ? teamStrength.calculateForClub(ownerEmail) : null;
        double ownStrength = ownLineup == null ? Double.NaN : ownLineup.averageRating();
        double ownBaseRating = ownLineup == null ? Double.NaN : ownLineup.players().stream()
                .mapToInt(player -> player.baseRating()).average().orElse(Double.NaN);

        boolean upset = false;
        for (var match : matches) {

            boolean isLiveFixture = liveScore != null
                    && match.fixtureId() == liveScore.fixtureId();

            int homeGoals;
            int awayGoals;

            if (isLiveFixture) {

                // Ne jamais recalculer un score joué en direct.
                homeGoals = liveScore.homeGoals();
                awayGoals = liveScore.awayGoals();

            } else {

                // Déterminer la puissance des deux équipes.
                double homeStrength = match.homePlayerControlled()
                        ? ownStrength
                        : PilotOpponentCatalog.ratingFor(
                                match.homeTeam());

                double awayStrength = match.awayPlayerControlled()
                        ? ownStrength
                        : PilotOpponentCatalog.ratingFor(
                                match.awayTeam());

                // Simuler le résultat selon les puissances.
                var score = scoreSimulator.simulate(
                        homeStrength,
                        awayStrength,
                        ThreadLocalRandom.current());

                homeGoals = score.homeGoals();
                awayGoals = score.awayGoals();
                if (match.homePlayerControlled()) {
                    upset = homeGoals > awayGoals && awayStrength - ownBaseRating >= 5;
                } else if (match.awayPlayerControlled()) {
                    upset = awayGoals > homeGoals && homeStrength - ownBaseRating >= 5;
                }
            }

            // Enregistrer chaque résultat en base.
            if (calendar.saveFixtureScore(
                    match.fixtureId(),
                    homeGoals,
                    awayGoals) != 1) {

                throw new IllegalStateException(
                        "Impossible d'enregistrer tous les scores de la journée.");
            }
        }
        var quickFixtures = matches.stream().map(CareerCalendarRepository.RoundMatch::fixtureId)
                .filter(id -> liveScore == null || id != liveScore.fixtureId()).toList();
        performances.recordQuickRound(ownerEmail, quickFixtures, liveScore == null);
        return upset;
    }

    private MatchResult toResult(long matchId, CareerCalendarRepository.PlayableFixture fixture) {
        return new MatchResult(
                matchId, fixture.round(), fixture.homeGoals(), fixture.awayGoals(),
                fixture.homePenalties(), fixture.awayPenalties());
    }

    private void advanceNeutralCupRounds(String ownerEmail, long seasonId, LocalDate playedOn) {
        var pending = calendar.findNextPendingNationalCupRound(seasonId);

        if (pending.isEmpty()) {
            return;
        }

        boolean playerCalendarFinished = calendar.findFirstPlayerMatch(seasonId).isEmpty();

        while (pending.isPresent()) {
            var round = pending.orElseThrow();

            if (round.playerParticipates()
                    || (!playerCalendarFinished && round.scheduledOn().isAfter(playedOn))) {
                return;
            }

            cupRounds.playRound(ownerEmail, round.competitionId(), round.round());
            pending = calendar.findNextPendingNationalCupRound(seasonId);
        }
    }

    private record CompletedLiveMatch(LiveMatchSessionService.Kickoff kickoff, LiveMatchEngine.State state) {
    }

    public record MatchResult(
            long matchId,
            int round,
            int homeGoals,
            int awayGoals,
            Integer homePenalties,
            Integer awayPenalties) {
    }

    public static class MatchNotFoundException extends RuntimeException {
        public MatchNotFoundException() {
            super("Match introuvable pour ce club.");
        }
    }

    public static class MatchNotPlayableException extends RuntimeException {
        public MatchNotPlayableException() {
            this("Seul le prochain match peut être joué.");
        }

        public MatchNotPlayableException(String message) {
            super(message);
        }
    }
}
