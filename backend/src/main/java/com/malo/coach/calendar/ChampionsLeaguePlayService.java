package com.malo.coach.calendar;

import com.malo.coach.calendar.MatchScoreSimulator.Score;

import com.malo.coach.calendar.ChampionsLeagueCalendarRepository.PlayedFixture;
import com.malo.coach.calendar.ChampionsLeagueKnockout.Match;
import com.malo.coach.calendar.ChampionsLeagueKnockout.MatchKey;
import com.malo.coach.calendar.ChampionsLeagueKnockout.OfficialResult;
import com.malo.coach.calendar.ChampionsLeagueKnockout.Round;
import com.malo.coach.calendar.ChampionsLeaguePhaseService.Team;
import com.malo.coach.calendar.NationalCupMatchResolver.PenaltyScore;
import com.malo.coach.club.ClubTeamStrengthService;
import com.malo.coach.club.ClubRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Objects;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
class ChampionsLeaguePlayService {
    private static final int LEAGUE_ROUNDS = 6;

    private final ChampionsLeagueCalendarRepository store;
    private final CareerCalendarRepository calendar;
    private final ClubRepository clubs;
    private final NationalCupPlanRepository cupPlans;
    private final ChampionsLeaguePhaseService phase;
    private final ChampionsLeagueKnockout knockout = new ChampionsLeagueKnockout();
    private final CareerOpponentMatchService opponents;
    private final ClubTeamStrengthService playerStrength;
    private final MatchScoreSimulator simulator;
    private final CareerMatchPerformanceService performances;

    ChampionsLeaguePlayService(ChampionsLeagueCalendarRepository store, CareerCalendarRepository calendar,
                               ChampionsLeaguePhaseService phase, CareerOpponentMatchService opponents,
                               ClubTeamStrengthService playerStrength, MatchScoreSimulator simulator,
                               CareerMatchPerformanceService performances, ClubRepository clubs, NationalCupPlanRepository cupPlans) {
        this.store = store;
        this.calendar = calendar;
        this.clubs = clubs;
        this.cupPlans = cupPlans;
        this.phase = phase;
        this.opponents = opponents;
        this.playerStrength = playerStrength;
        this.simulator = simulator;
        this.performances = performances;
    }

    // Appelé dans la transaction de carrière, après verrouillage du club.
    OptionalDouble playPlayerRound(String email, long clubId, long seasonId, long competitionId, int round,
                         long playerMatchId, EuropeanMatchRules.Result live) {
        var matches = store.matches(competitionId);
        if (cupPlans.hasFullCup(seasonId) && matches.stream().anyMatch(f -> f.round() < round && !f.played())) {
            throw new CareerMatchSimulationService.MatchNotPlayableException("Un tour européen précédent reste à régler.");
        }
        var teams = indexTeams(competitionId);
        var pending = matches.stream().filter(f -> f.round() == round && !f.played()).toList();
        var playerFixture = pending.stream().filter(f -> f.id() == playerMatchId).findFirst().orElseThrow();
        var lineups = playRound(email, clubId, pending, matches, teams, playerMatchId, live);
        materialize(seasonId, competitionId);
        long opponent = teams.get(playerFixture.home()).playerControlled() ? playerFixture.away() : playerFixture.home();
        return OptionalDouble.of(lineups.get(opponent).averageOriginalRating());
    }

    void advanceNeutral(String email, long clubId, long seasonId) {
        if (cupPlans.hasFullCup(seasonId)) return;
        for (String code : List.of(ChampionsLeagueCalendarRepository.CODE, ChampionsLeagueCalendarRepository.EUROPA)) {
            store.findActiveCompetition(seasonId, code)
                    .ifPresent(id -> advanceNeutral(email, clubId, seasonId, id));
        }
    }

    // Le futur orchestrateur fournit l'horizon sportif. Aucun effet de bord à la lecture.
    @Transactional
    void advanceNeutralThrough(String email, long seasonId, LocalDate through) {
        Objects.requireNonNull(through, "La date limite des tours neutres est obligatoire.");
        var club = clubs.findByOwnerEmailForUpdate(email).orElseThrow(CareerMatchSimulationService.MatchNotFoundException::new);
        if (calendar.findSeasonForClub(club.getId(), seasonId).isEmpty() || !cupPlans.hasFullCup(seasonId)) {
            throw new IllegalArgumentException("Saison complète introuvable pour ce club.");
        }
        var editions = java.util.stream.Stream.of(ChampionsLeagueCalendarRepository.CODE, ChampionsLeagueCalendarRepository.EUROPA)
                .map(code -> store.findActiveCompetition(seasonId, code)).flatMap(Optional::stream).toList();
        while (true) {
            var next = editions.stream().map(this::nextNeutralCandidate).flatMap(Optional::stream)
                    .min(Comparator.comparing((PendingRound round) -> round.first().date())
                            .thenComparingLong(PendingRound::competition));
            if (next.isEmpty()) return;
            var round = next.orElseThrow();
            var horizon = calendar.findFirstPlayerMatch(seasonId).map(CareerMatch::scheduledOn).orElse(through);
            if (round.first().date().isAfter(through) || round.first().date().isAfter(horizon)) return;
            var teams = indexTeams(round.competition());
            var pending = round.matches().stream().filter(f -> f.round() == round.first().round() && !f.played()).toList();
            if (pending.stream().anyMatch(f -> teams.get(f.home()).playerControlled()
                    || teams.get(f.away()).playerControlled())) return;
            playRound(email, club.getId(), pending, round.matches(), teams, null, null);
            materialize(seasonId, round.competition());
        }
    }

    private Optional<PendingRound> nextNeutralCandidate(long competition) {
        var matches = store.matches(competition);
        return matches.stream().filter(f -> !f.played()).findFirst().map(first -> new PendingRound(competition, first, matches));
    }

    private record PendingRound(long competition, PlayedFixture first, List<PlayedFixture> matches) {
    }

    private void advanceNeutral(String email, long clubId, long seasonId, long competitionId) {
        var teams = indexTeams(competitionId);
        while (true) {
            var matches = store.matches(competitionId);
            var first = matches.stream().filter(f -> !f.played()).findFirst();
            if (first.isEmpty()) return;
            var day = first.orElseThrow();
            LocalDate horizon = calendar.findFirstPlayerMatch(seasonId).map(CareerMatch::scheduledOn)
                    .orElse(LocalDate.MAX);
            if (day.date().isAfter(horizon)) return;
            var pending = matches.stream().filter(f -> f.round() == day.round() && !f.played()).toList();
            if (pending.stream().anyMatch(f -> teams.get(f.home()).playerControlled()
                    || teams.get(f.away()).playerControlled())) return;
            playRound(email, clubId, pending, matches, teams, null, null);
            materialize(seasonId, competitionId);
        }
    }

    EuropeanMatchRules rules(long competitionId, long matchId) {
        var matches = store.matches(competitionId);
        var match = matches.stream().filter(f -> f.id() == matchId).findFirst().orElseThrow();
        return rules(match, matches);
    }

    private static EuropeanMatchRules rules(PlayedFixture match, List<PlayedFixture> matches) {
        int round = match.round();
        if (round == 13) return new EuropeanMatchRules(true, true, 0, 0);
        if (round <= LEAGUE_ROUNDS || round % 2 != 0) return new EuropeanMatchRules(false, false, 0, 0);
        var firstLeg = matches.stream().filter(f -> f.round() == round - 1
                && match.slot().equals(f.slot()) && f.played()).findFirst()
                .orElseThrow(CareerMatchSimulationService.MatchNotPlayableException::new);
        return new EuropeanMatchRules(false, true, firstLeg.awayGoals(), firstLeg.homeGoals());
    }

    private Map<Long, CareerOpponentLineupService.Lineup> playRound(String email, long clubId,
                           List<PlayedFixture> pending, List<PlayedFixture> matches,
                           Map<Long, Team> teams, Long playerMatchId, EuropeanMatchRules.Result live) {
        var realTeamIds = pending.stream().flatMap(f -> java.util.stream.Stream.of(f.home(), f.away()))
                .filter(id -> !teams.get(id).playerControlled()).distinct().toList();
        var lineups = opponents.load(clubId, realTeamIds);
        var random = ThreadLocalRandom.current();
        List<Long> quick = new ArrayList<>();
        for (var fixture : pending) {
            if (live != null && playerMatchId.equals(fixture.id())) {
                store.saveScore(fixture.id(), live);
                continue;
            }
            if (playerMatchId == null && (teams.get(fixture.home()).playerControlled()
                    || teams.get(fixture.away()).playerControlled())) {
                throw new IllegalStateException("Le club utilisateur doit jouer sa rencontre européenne.");
            }
            double home = strength(email, fixture.home(), lineups);
            double away = strength(email, fixture.away(), lineups);
            var rules = rules(fixture, matches);
            store.saveScore(fixture.id(), rules.simulate(simulator, home, away, random));
            quick.add(fixture.id());
        }
        if (!quick.isEmpty()) performances.recordQuickRound(email, quick, false, lineups);
        return lineups;
    }

    private double strength(String email, long teamId, Map<Long, CareerOpponentLineupService.Lineup> lineups) {
        var lineup = lineups.get(teamId);
        return lineup == null ? playerStrength.calculateForClub(email).averageRating() : lineup.effectiveStrength();
    }

    private void materialize(long seasonId, long competitionId) {
        var bracket = store.europa(competitionId) ? Optional.of(europaView(competitionId).knockout())
                : view(competitionId).knockout();
        bracket.ifPresent(tree -> tree.ties().forEach(tie -> tie.matches().forEach(match ->
                store.insertKnockoutFixture(seasonId, competitionId, roundNumber(match.key()), match))));
    }

    Optional<View> find(long seasonId) {
        return store.findActiveCompetition(seasonId, ChampionsLeagueCalendarRepository.CODE).map(this::view);
    }

    Optional<EuropaView> findEuropa(long seasonId) {
        return store.findActiveCompetition(seasonId, ChampionsLeagueCalendarRepository.EUROPA).map(this::europaView);
    }

    static CareerLeagueStanding unseeded(Team team) {
        return new CareerLeagueStanding(0, team.id(), team.name(), team.playerControlled(),
                0, 0, 0, 0, 0, 0, 0, 0, team.clubLogoId());
    }

    private EuropaView europaView(long competitionId) {
        var teams = store.teams(competitionId);
        var standings = teams.stream().map(ChampionsLeaguePlayService::unseeded).toList();
        var matches = store.matches(competitionId);
        // Les allers des huitièmes sont le tirage officiel. Le retour et les tours suivants en découlent.
        var opening = matches.stream().filter(f -> f.round() == 7)
                .sorted(java.util.Comparator.comparingInt(PlayedFixture::slot))
                .flatMap(f -> java.util.stream.Stream.of(standing(standings, f.home()), standing(standings, f.away())))
                .toList();
        var bracket = knockout.build(new ChampionsLeagueKnockout.Draw(opening), matches.stream()
                .filter(PlayedFixture::played).map(f -> official(f, standings)).toList());
        var player = teams.stream().filter(Team::playerControlled).findFirst();
        var next = player.flatMap(team -> matches.stream().filter(f -> !f.played()
                && (f.home() == team.id() || f.away() == team.id())).findFirst());
        return new EuropaView(store.load(competitionId), store.extraLeague(competitionId), teams, matches, next, bracket);
    }

    private Map<Long, Team> indexTeams(long competitionId) {
        return store.teams(competitionId).stream().collect(Collectors.toMap(Team::id, Function.identity()));
    }

    private View view(long competitionId) {
        var teams = store.teams(competitionId);
        var indexed = teams.stream().collect(Collectors.toMap(Team::id, Function.identity()));
        var matches = store.matches(competitionId);
        var league = matches.stream().filter(f -> f.round() <= LEAGUE_ROUNDS).toList();
        var table = phase.standings(teams, league.stream().map(f ->
                        new ChampionsLeaguePhaseService.Fixture(f.id(), indexed.get(f.home()), indexed.get(f.away())))
                .toList(), league.stream().filter(PlayedFixture::played)
                .map(f -> new CareerFixtureScore(f.id(), f.homeGoals(), f.awayGoals())).toList());
        var bracket = table.complete() ? Optional.of(knockout.build(table, matches.stream()
                .filter(f -> f.round() > LEAGUE_ROUNDS && f.played())
                .map(f -> official(f, table.standings())).toList())) : Optional.<ChampionsLeagueKnockout.Bracket>empty();
        return new View(store.load(competitionId), teams, matches, table, bracket);
    }

    private static OfficialResult official(PlayedFixture f, List<CareerLeagueStanding> standings) {
        var match = new Match(new MatchKey(knockoutRound(f.round()), f.slot(), leg(f.round())),
                standing(standings, f.home()), standing(standings, f.away()));
        Score extra = f.homeExtra() == null ? null : new Score(f.homeExtra(), f.awayExtra());
        return new OfficialResult(match, new Score(f.homeGoals() - (extra == null ? 0 : extra.homeGoals()),
                f.awayGoals() - (extra == null ? 0 : extra.awayGoals())), extra,
                f.homePenalties() == null ? null : new PenaltyScore(f.homePenalties(), f.awayPenalties()));
    }

    private static CareerLeagueStanding standing(List<CareerLeagueStanding> standings, long teamId) {
        return standings.stream().filter(row -> row.teamId() == teamId).findFirst().orElseThrow();
    }

    private static Round knockoutRound(int round) {
        return Round.values()[(round - 7) / 2];
    }

    private static int leg(int round) {
        return 2 - round % 2;
    }

    static int roundNumber(MatchKey key) {
        return 6 + 2 * key.round().ordinal() + key.leg();
    }

    record View(ChampionsLeagueCalendarRepository.Plan plan, List<Team> teams, List<PlayedFixture> results,
                ChampionsLeaguePhaseService.Table table, Optional<ChampionsLeagueKnockout.Bracket> knockout) {
    }

    record EuropaView(ChampionsLeagueCalendarRepository.Plan plan, Long extraLeagueId, List<Team> teams,
                      List<PlayedFixture> results, Optional<PlayedFixture> nextMatch,
                      ChampionsLeagueKnockout.Bracket knockout) {
    }
}
