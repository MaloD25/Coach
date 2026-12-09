package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import com.malo.coach.calendar.CareerOpponentMatchService.Comparison;
import com.malo.coach.calendar.CareerOpponentMatchService.Rating;
import com.malo.coach.calendar.MatchScoreSimulator.Score;
import com.malo.coach.calendar.NationalCupMatchResolver.PenaltyScore;
import com.malo.coach.club.ClubRepository;
import com.malo.coach.club.ClubTeamStrengthService;
import com.malo.coach.news.ClubNewsService;
import com.malo.coach.news.MatchEditorialFacts;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class CareerMatchSimulationService {

    private final ClubRepository clubs;
    private final CareerCalendarRepository calendar;
    private final NationalCupRoundService cupRounds;
    private final CareerMatchPerformanceService performances;
    private final ClubTeamStrengthService teamStrength;
    private final CareerSupporterService supporters;
    private final CareerEconomyService economy;
    private final CareerSeasonReportRepository reports;

    private final MatchScoreSimulator scoreSimulator;
    private final CareerOpponentMatchService opponents;
    private final ClubNewsService news;
    private final ChampionsLeaguePlayService european;
    private final SportingSeasonProgressService sportingProgress;
    private final ObjectMapper json;

    public CareerMatchSimulationService(
            ClubRepository clubs,
            CareerCalendarRepository calendar,
            NationalCupRoundService cupRounds,
            CareerMatchPerformanceService performances,
            ClubTeamStrengthService teamStrength,
            ClubNewsService news,
            CareerSupporterService supporters,
            CareerEconomyService economy,
            CareerSeasonReportRepository reports,
            MatchScoreSimulator scoreSimulator,
            CareerOpponentMatchService opponents, ChampionsLeaguePlayService european,
            SportingSeasonProgressService sportingProgress, ObjectMapper json) {

        this.clubs = clubs;
        this.calendar = calendar;
        this.cupRounds = cupRounds;
        this.performances = performances;
        this.teamStrength = teamStrength;
        this.news = news;
        this.supporters = supporters;
        this.economy = economy;
        this.reports = reports;
        this.scoreSimulator = scoreSimulator;
        this.opponents = opponents;
        this.european = european;
        this.sportingProgress = sportingProgress;
        this.json = json;
    }

    @Transactional
    public MatchResult playMatch(String ownerEmail, long matchId) {
        return settleMatch(ownerEmail, matchId, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    MatchResult saveLiveResult(String ownerEmail, long matchId, LiveMatchSessionService.Kickoff kickoff,
            LiveMatchEngine.State state, PenaltyScore penalties) {
        if (kickoff.fixture().matchId() != matchId) {
            throw new IllegalStateException("Le coup d'envoi ne correspond pas au match à valider.");
        }
        if (!state.finished()) {
            throw new MatchNotPlayableException("Le match en direct n'est pas encore terminé.");
        }
        return settleMatch(ownerEmail, matchId, new CompletedLiveMatch(kickoff, state, penalties));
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

        if (live == null) requireNoLiveShootout(fixture, matchId);

        if (fixture.sportingFormat().full()) {
            sportingProgress.requirePlayerMatch(club.getId(), fixture.seasonId(), matchId);
        }
        var nextMatch = calendar.findFirstPlayerMatch(fixture.seasonId())
                .filter(next -> next.matchId() == matchId)
                .orElseThrow(MatchNotPlayableException::new);

        if (ChampionsLeagueCalendarRepository.isEuropean(fixture.competitionCode())) {
            EuropeanMatchRules.Result result = null;
            if (live != null) {
                var rules = european.rules(fixture.competitionId(), matchId);
                result = rules.resolveLive(live.state(), live.kickoff().endMinute(), live.penalties());
            }
            var opponentRating = european.playPlayerRound(ownerEmail, club.getId(), fixture.seasonId(), fixture.competitionId(),
                    fixture.round(), matchId, result);
            if (live != null) performances.recordLive(matchId, live.kickoff(), live.state());
            var official = calendar.findPlayablePlayerFixture(club.getId(), matchId).orElseThrow();
            if (live != null) opponentRating = supporterRating(fixture, null, live);
            var sporting = sportingResult(matchId, official, opponentRating);
            supporters.afterMatch(club, sporting);
            economy.afterMatch(club, sporting);
            advanceHistoricalCompetitions(ownerEmail, fixture, nextMatch.scheduledOn());
            if (ChampionsLeagueCalendarRepository.EUROPA.equals(fixture.competitionCode())) {
                var facts = live == null ? MatchEditorialFacts.NONE
                        : LiveMatchNewsFacts.fromMatch(live.kickoff(), live.state());
                news.publishMatchResult(ownerEmail, fixture.seasonId(), matchId, facts);
            }
            return toResult(matchId, official);
        }

        Comparison comparison = switch (fixture.competitionCode()) {
            case "PILOT_LEAGUE" -> playLeagueRound(ownerEmail, matchId, fixture, liveScore);
            case "NATIONAL_CUP" -> cupRounds.playRound(ownerEmail, fixture.competitionId(), fixture.round(), matchId,
                    liveScore, live == null ? null : liveCupResult(fixture, live));
            default -> throw new IllegalStateException("Compétition non prise en charge.");
        };

        if (!fixture.sportingFormat().full()) {
            advanceNeutralCupRounds(ownerEmail, fixture.seasonId(), nextMatch.scheduledOn());
        }

        var official = calendar.findPlayablePlayerFixture(
                club.getId(), matchId)
                .filter(played -> played.homeGoals() != null
                        && played.awayGoals() != null)
                .orElseThrow(() -> new IllegalStateException(
                        "Le résultat du match est introuvable."));

        var sportingResult = sportingResult(matchId, official, supporterRating(fixture, comparison, live));
        supporters.afterMatch(club, sportingResult);
        economy.afterMatch(club, sportingResult);
        if (live != null) {
            performances.recordLive(matchId, live.kickoff(), live.state());
        }
        boolean wonOnScore = official.playerAtHome() ? official.homeGoals() > official.awayGoals()
                : official.awayGoals() > official.homeGoals();
        var facts = live == null ? MatchEditorialFacts.quick(comparison != null && comparison.isUpset(wonOnScore))
                : LiveMatchNewsFacts.fromMatch(live.kickoff(), live.state());
        news.publishMatchResult(ownerEmail, fixture.seasonId(), matchId, facts);
        if (!fixture.sportingFormat().full()) {
            european.advanceNeutral(ownerEmail, club.getId(), fixture.seasonId());
        }

        return toResult(matchId, official);

    }

    private static OptionalDouble supporterRating(CareerCalendarRepository.PlayableFixture fixture,
            Comparison comparison, CompletedLiveMatch live) {
        if (live != null) {
            var kickoff = live.kickoff();
            if (!kickoff.opponent().opponentIdentities().isEmpty()) {
                return OptionalDouble.of(kickoff.opponent().averageOriginalRating());
            }
            var saved = kickoff.fixture();
            return PilotOpponentCatalog.findRating(saved.playerAtHome() ? saved.awayTeam() : saved.homeTeam())
                    .stream().asDoubleStream().findFirst();
        }
        if (fixture.realOpponent()) {
            if (comparison == null) {
                throw new IllegalStateException("Note de référence de l'adversaire réel introuvable.");
            }
            return OptionalDouble.of(comparison.opponentOriginal());
        }
        return PilotOpponentCatalog.findRating(fixture.opponentName()).stream().asDoubleStream().findFirst();
    }

    private OfficialCareerResult sportingResult(long fixtureId, CareerCalendarRepository.PlayableFixture fixture,
            OptionalDouble opponentRating) {
        boolean atHome = fixture.playerAtHome();
        var outcome = OfficialCareerResult.Outcome.fromScore(
                atHome ? fixture.homeGoals() : fixture.awayGoals(),
                atHome ? fixture.awayGoals() : fixture.homeGoals(),
                atHome ? fixture.homePenalties() : fixture.awayPenalties(),
                atHome ? fixture.awayPenalties() : fixture.homePenalties());
        if (ChampionsLeagueCalendarRepository.isEuropean(fixture.competitionCode()) && fixture.homePenalties() != null) {
            outcome = OfficialCareerResult.Outcome.fromScore(
                    atHome ? fixture.homePenalties() : fixture.awayPenalties(),
                    atHome ? fixture.awayPenalties() : fixture.homePenalties(), null, null);
        }
        boolean wonTitle = switch (fixture.competitionCode()) {
            case "PILOT_LEAGUE" -> calendar.isCompetitionCompleted(fixture.competitionId())
                    && calendar.findPilotLeagueStandings(fixture.seasonId()).stream().findFirst()
                            .filter(CareerLeagueStanding::playerControlled).isPresent();
            case "NATIONAL_CUP" -> fixture.round() == NationalCupFormat.finalRound(fixture.fullNationalCup()) && reports.findCupWinner(fixture.seasonId())
                    .filter(CareerSeasonReportRepository.CupWinner::playerControlled).isPresent();
            case ChampionsLeagueCalendarRepository.CODE, ChampionsLeagueCalendarRepository.EUROPA -> fixture.round() == 13
                    && outcome == OfficialCareerResult.Outcome.WIN;
            default -> false;
        };
        return new OfficialCareerResult(fixtureId, fixture.competitionId(), fixture.competitionCode(),
                opponentRating, outcome, wonTitle);
    }

    private Comparison playLeagueRound(
            String ownerEmail,
            long matchId,
            CareerCalendarRepository.PlayableFixture fixture,
            CareerFixtureScore liveScore) {

        var participants = Set.copyOf(calendar.findLeagueParticipantIds(fixture.seasonId(), fixture.competitionId()));
        var matches = calendar.findRoundMatches(fixture.seasonId(), fixture.competitionId(), fixture.round());
        validateLeagueRound(participants, matches, matchId);
        if (liveScore != null && liveScore.fixtureId() != matchId) {
            throw new IllegalStateException("Le score du direct ne correspond pas au match du joueur.");
        }

        // Pour un match rapide, calculer la puissance
        // à partir de la véritable composition enregistrée.
        // En direct, le score du joueur est déjà connu.
        var own = liveScore == null ? Rating.of(teamStrength.calculateForClub(ownerEmail)) : null;
        var realTeamIds = new HashSet<Long>();
        for (var match : matches) {
            if (liveScore != null && match.fixtureId() == liveScore.fixtureId()) continue;
            if (match.homeRealOpponent()) realTeamIds.add(match.homeTeamId());
            if (match.awayRealOpponent()) realTeamIds.add(match.awayTeamId());
        }
        var realLineups = opponents.load(fixture.careerClubId(), realTeamIds);

        Comparison comparison = null;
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
                Rating home = match.homePlayerControlled() ? own
                        : CareerOpponentMatchService.rating(realLineups, match.homeTeamId(), match.homeTeam());
                Rating away = match.awayPlayerControlled() ? own
                        : CareerOpponentMatchService.rating(realLineups, match.awayTeamId(), match.awayTeam());

                // Simuler le résultat selon les puissances.
                var score = scoreSimulator.simulate(
                        home.effective(),
                        away.effective(),
                        ThreadLocalRandom.current());

                homeGoals = score.homeGoals();
                awayGoals = score.awayGoals();
                if (match.homePlayerControlled()) {
                    comparison = new Comparison(home.original(), away.original());
                } else if (match.awayPlayerControlled()) {
                    comparison = new Comparison(away.original(), home.original());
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
        performances.recordQuickRound(ownerEmail, quickFixtures, liveScore == null, realLineups);
        return comparison;
    }

    private static void validateLeagueRound(Set<Long> participants,
            List<CareerCalendarRepository.RoundMatch> matches, long playerMatchId) {
        if (participants.size() < 2 || participants.size() % 2 != 0 || matches.size() != participants.size() / 2) {
            throw new IllegalStateException("La journée de championnat est incomplète.");
        }

        var scheduled = new HashSet<Long>();
        long playerMatches = 0;
        for (var match : matches) {
            if (match.official()) {
                throw new IllegalStateException("La journée contient une rencontre déjà officialisée.");
            }
            if (!scheduled.add(match.homeTeamId()) || !scheduled.add(match.awayTeamId())) {
                throw new IllegalStateException("Une équipe est programmée plusieurs fois dans la journée.");
            }
            if (match.homePlayerControlled() || match.awayPlayerControlled()) {
                if (match.fixtureId() != playerMatchId) {
                    throw new IllegalStateException("La rencontre du joueur ne correspond pas à la journée.");
                }
                playerMatches++;
            }
        }
        if (!scheduled.equals(participants) || playerMatches != 1) {
            throw new IllegalStateException("Les participants de la journée ne correspondent pas au championnat.");
        }
    }

    private MatchResult toResult(long matchId, CareerCalendarRepository.PlayableFixture fixture) {
        return new MatchResult(
                matchId, fixture.round(), fixture.homeGoals(), fixture.awayGoals(),
                fixture.homePenalties(), fixture.awayPenalties(),
                fixture.playerAtHome() ? null : fixture.opponentClubLogoId(),
                fixture.playerAtHome() ? fixture.opponentClubLogoId() : null);
    }

    private void advanceHistoricalCompetitions(String ownerEmail, CareerCalendarRepository.PlayableFixture fixture,
            LocalDate playedOn) {
        if (!fixture.sportingFormat().full()) {
            advanceNeutralCupRounds(ownerEmail, fixture.seasonId(), playedOn);
            european.advanceNeutral(ownerEmail, fixture.careerClubId(), fixture.seasonId());
        }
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

    private void requireNoLiveShootout(CareerCalendarRepository.PlayableFixture fixture, long matchId) {
        if (!"NATIONAL_CUP".equals(fixture.competitionCode())
                && !ChampionsLeagueCalendarRepository.isEuropean(fixture.competitionCode())) return;
        var saved = calendar.findLiveProgressJson(matchId)
                .map(raw -> json.readValue(raw, LiveMatchSessionService.Progress.class)).orElse(null);
        if (saved != null && (saved.shootout() != null || requiresShootout(fixture, matchId, saved.state()))) {
            throw new MatchNotPlayableException("La séance de tirs au but doit être jouée en direct.");
        }
    }

    EuropeanMatchRules liveRules(CareerCalendarRepository.PlayableFixture fixture, long matchId) {
        if (ChampionsLeagueCalendarRepository.isEuropean(fixture.competitionCode())) {
            return european.rules(fixture.competitionId(), matchId);
        }
        return fixture.fullNationalCup() ? NationalCupFormat.fullMatchRules(fixture.round()) : null;
    }

    boolean requiresShootout(CareerCalendarRepository.PlayableFixture fixture, long matchId, LiveMatchEngine.State state) {
        if (!state.finished()) return false;
        var rules = liveRules(fixture, matchId);
        return rules == null ? "NATIONAL_CUP".equals(fixture.competitionCode()) && state.homeGoals() == state.awayGoals()
                : rules.tied(new Score(state.homeGoals(), state.awayGoals()));
    }

    private static EuropeanMatchRules.Result liveCupResult(CareerCalendarRepository.PlayableFixture fixture,
            CompletedLiveMatch live) {
        if (fixture.fullNationalCup()) {
            return NationalCupFormat.fullMatchRules(fixture.round()).resolveLive(live.state(),
                    live.kickoff().endMinute(), live.penalties());
        }
        var score = new Score(live.state().homeGoals(), live.state().awayGoals());
        if ((score.homeGoals() == score.awayGoals()) != (live.penalties() != null)) {
            throw new MatchNotPlayableException("La séance de tirs au but n’est pas terminée.");
        }
        return new EuropeanMatchRules.Result(score, null, live.penalties());
    }

    private record CompletedLiveMatch(LiveMatchSessionService.Kickoff kickoff, LiveMatchEngine.State state,
            PenaltyScore penalties) {
    }

    public record MatchResult(
            long matchId,
            int round,
            int homeGoals,
            int awayGoals,
            Integer homePenalties,
            Integer awayPenalties,
            Long homeClubLogoId,
            Long awayClubLogoId) {
        public MatchResult(long matchId, int round, int homeGoals, int awayGoals,
                Integer homePenalties, Integer awayPenalties) {
            this(matchId, round, homeGoals, awayGoals, homePenalties, awayPenalties, null, null);
        }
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
