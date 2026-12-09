package com.malo.coach.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

import com.malo.coach.calendar.CareerOpponentMatchService.Comparison;
import com.malo.coach.calendar.CareerOpponentMatchService.Rating;
import com.malo.coach.club.ClubRepository;
import com.malo.coach.club.ClubTeamStrengthService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NationalCupRoundService {

    private static final int WEEKS_BETWEEN_ROUNDS = 4;

    private final ClubRepository clubs;
    private final CareerCalendarRepository calendar;
    private final NationalCupPlanRepository plans;
    private final CareerMatchPerformanceService performances;
    private final CareerOpponentMatchService opponents;
    private final ClubTeamStrengthService teamStrength;
    private final MatchScoreSimulator simulator;
    private final NationalCupMatchResolver resolver = new NationalCupMatchResolver();

    public NationalCupRoundService(
            ClubRepository clubs,
            CareerCalendarRepository calendar, NationalCupPlanRepository plans, CareerMatchPerformanceService performances,
            CareerOpponentMatchService opponents, ClubTeamStrengthService teamStrength, MatchScoreSimulator simulator) {
        this.clubs = clubs;
        this.calendar = calendar;
        this.plans = plans;
        this.performances = performances;
        this.opponents = opponents;
        this.teamStrength = teamStrength;
        this.simulator = simulator;
    }

    @Transactional
    long initializeFullCup(String ownerEmail, long seasonId, List<Long> ranking, List<LocalDate> dates, Random random) {
        var club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                .orElseThrow(() -> new IllegalArgumentException("Club introuvable."));
        var season = calendar.findSeasonForClub(club.getId(), seasonId)
                .orElseThrow(() -> new IllegalArgumentException("Saison introuvable pour ce club."));
        var draw = new NationalCupDraw().drawFull(plans.participants(seasonId), ranking, random);
        if (dates == null || dates.size() != draw.format().rounds()) {
            throw new IllegalArgumentException("Une date réservée est requise pour chaque tour.");
        }
        LocalDate previous = null;
        for (LocalDate date : dates) {
            if (date == null || date.isBefore(season.startsOn()) || (previous != null && !date.isAfter(previous))) {
                throw new IllegalArgumentException("Les dates réservées doivent suivre l'ordre des tours.");
            }
            previous = date;
        }
        long competition = calendar.insertCompetition(seasonId, "NATIONAL_CUP", "Coupe nationale");
        plans.save(seasonId, competition, draw, dates);
        for (int i = 0; i < draw.preliminaries().size(); i++) {
            var pair = draw.preliminaries().get(i);
            plans.insertFixture(seasonId, competition, draw.format(), 1, i + 1, dates.getFirst(), pair.home(), pair.away());
        }
        return competition;
    }

    @Transactional
    public void playRound(String ownerEmail, long competitionId, int round) {
        playRound(ownerEmail, competitionId, round, null, null, null);
    }

    @Transactional
    Comparison playRound(String ownerEmail, long competitionId, int round, Long playerMatchId,
            CareerFixtureScore liveScore, EuropeanMatchRules.Result liveCupResult) {
        // On réutilise le verrou du club pris par la simulation de ligue.
        var club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                .orElseThrow(() -> new IllegalArgumentException("Club introuvable."));

        long seasonId = calendar.findNationalCupSeasonId(club.getId(), competitionId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Coupe nationale introuvable pour ce club."));

        var format = NationalCupFormat.forTeams(plans.teamCount(competitionId));
        int expectedFixtures = format.matches(round);
        var fixtures = calendar.findNationalCupRound(seasonId, competitionId, round);

        if (fixtures.size() != expectedFixtures) {
            throw new IllegalStateException("Les affiches de ce tour ne sont pas complètes.");
        }

        if (liveScore != null && fixtures.stream().noneMatch(fixture -> fixture.id() == liveScore.fixtureId())) {
            throw new IllegalStateException("Le match du direct ne fait pas partie de ce tour.");
        }

        if (fixtures.stream().allMatch(fixture -> fixture.homeGoals() != null)) {
            return null;
        }

        if (fixtures.stream().anyMatch(fixture -> fixture.homeGoals() != null)) {
            throw new IllegalStateException("Ce tour est déjà partiellement joué.");
        }

        LocalDate roundDate = fixtures.getFirst().scheduledOn();

        if (fixtures.stream().anyMatch(fixture -> !roundDate.equals(fixture.scheduledOn()))) {
            throw new IllegalStateException("Les matchs d'un tour doivent partager la même date.");
        }

        if (format.full()) {
            validateFullRound(fixtures, playerMatchId);
            if (!roundDate.equals(plans.date(competitionId, round))) {
                throw new IllegalStateException("Le tour de coupe ne correspond pas au créneau réservé.");
            }
        }

        var random = ThreadLocalRandom.current();
        var realTeamIds = new HashSet<Long>();
        for (var fixture : fixtures) {
            if (liveScore != null && fixture.id() == liveScore.fixtureId()) continue;
            if (fixture.homeRealOpponent()) realTeamIds.add(fixture.homeTeamId());
            if (fixture.awayRealOpponent()) realTeamIds.add(fixture.awayTeamId());
        }
        var realLineups = opponents.load(club.getId(), realTeamIds);
        Comparison comparison = null;
        List<Long> winners = new ArrayList<>(expectedFixtures);

        for (var fixture : fixtures) {
            boolean isLiveFixture = liveScore != null && fixture.id() == liveScore.fixtureId();
            if (isLiveFixture) {
                winners.add(settleLive(fixture, format, liveCupResult));
                continue;
            }

            if (!format.full() && !fixture.homeRealOpponent() && !fixture.awayRealOpponent()) {
                winners.add(settleHistorical(fixture, random.nextInt(4), random.nextInt(4), random));
                continue;
            }

            Rating home = fixture.homePlayerControlled() ? Rating.of(teamStrength.calculateForClub(ownerEmail))
                    : CareerOpponentMatchService.rating(realLineups, fixture.homeTeamId(), fixture.homeTeam());
            Rating away = fixture.awayPlayerControlled() ? Rating.of(teamStrength.calculateForClub(ownerEmail))
                    : CareerOpponentMatchService.rating(realLineups, fixture.awayTeamId(), fixture.awayTeam());
            if (fixture.homePlayerControlled()) {
                comparison = new Comparison(home.original(), away.original());
            } else if (fixture.awayPlayerControlled()) {
                comparison = new Comparison(away.original(), home.original());
            }
            if (format.full()) {
                winners.add(settleFull(fixture, NationalCupFormat.fullMatchRules(round).simulate(
                        simulator, home.effective(), away.effective(), random)));
            } else {
                var score = simulator.simulate(home.effective(), away.effective(), random);
                winners.add(settleHistorical(fixture, score.homeGoals(), score.awayGoals(), random));
            }
        }

        var quickFixtures = fixtures.stream().map(CareerCalendarRepository.CupFixture::id)
                .filter(id -> liveScore == null || id != liveScore.fixtureId()).toList();
        performances.recordQuickRound(ownerEmail, quickFixtures, false, realLineups);

        if (round < format.rounds()) {
            materializeNextRound(seasonId, competitionId, format, round, roundDate, winners);
        }
        return comparison;
    }

    private static void validateFullRound(List<CareerCalendarRepository.CupFixture> fixtures, Long playerMatchId) {
        var teams = new HashSet<Long>();
        Long scheduledPlayerMatch = null;
        for (var fixture : fixtures) {
            if (!teams.add(fixture.homeTeamId()) || !teams.add(fixture.awayTeamId())) {
                throw new IllegalStateException("Une équipe est programmée plusieurs fois dans le tour.");
            }
            if (fixture.homePlayerControlled() || fixture.awayPlayerControlled()) {
                if (scheduledPlayerMatch != null) {
                    throw new IllegalStateException("Plusieurs matchs du club utilisateur sont programmés.");
                }
                scheduledPlayerMatch = fixture.id();
            }
        }
        if (!java.util.Objects.equals(scheduledPlayerMatch, playerMatchId)) {
            throw new IllegalStateException("Le club utilisateur doit jouer sa rencontre de coupe.");
        }
    }

    private long settleHistorical(CareerCalendarRepository.CupFixture fixture, int home, int away, Random random) {
        var result = resolver.resolve(home, away, random);
        requireSaved(calendar.saveNationalCupScore(fixture.id(), result));
        return result.winner() == NationalCupMatchResolver.Side.HOME ? fixture.homeTeamId() : fixture.awayTeamId();
    }

    private long settleFull(CareerCalendarRepository.CupFixture fixture, EuropeanMatchRules.Result result) {
        requireSaved(calendar.saveNationalCupScore(fixture.id(), result));
        boolean homeWins = result.shootout() == null ? result.homeGoals() > result.awayGoals()
                : result.shootout().homeScored() > result.shootout().awayScored();
        return homeWins ? fixture.homeTeamId() : fixture.awayTeamId();
    }

    private long settleLive(CareerCalendarRepository.CupFixture fixture, NationalCupFormat format,
            EuropeanMatchRules.Result result) {
        if (format.full()) return settleFull(fixture, result);
        var penalties = result.shootout();
        boolean homeWins = penalties == null ? result.homeGoals() > result.awayGoals()
                : penalties.homeScored() > penalties.awayScored();
        var side = homeWins ? NationalCupMatchResolver.Side.HOME : NationalCupMatchResolver.Side.AWAY;
        requireSaved(calendar.saveNationalCupScore(fixture.id(),
                new NationalCupMatchResolver.Result(result.homeGoals(), result.awayGoals(), side, penalties)));
        return homeWins ? fixture.homeTeamId() : fixture.awayTeamId();
    }

    private static void requireSaved(int updated) {
        if (updated != 1) {
            throw new IllegalStateException("Impossible d'enregistrer le résultat de coupe.");
        }
    }

    private void materializeNextRound(long season, long competition, NationalCupFormat format, int round,
            LocalDate roundDate, List<Long> winners) {
        int next = round + 1;
        var entrants = format.phase(round) == NationalCupFormat.Phase.PRELIMINARY
                ? plans.seeds(competition).stream().map(seed -> seed.resolve(winners)).toList()
                : winners;
        if (entrants.size() != 2 * format.matches(next) || new HashSet<>(entrants).size() != entrants.size()) {
            throw new IllegalStateException("Le tableau du prochain tour est incomplet ou contient des doublons.");
        }
        LocalDate date = format.full() ? plans.date(competition, next) : findNextRoundDate(season, roundDate);
        for (int index = 0; index < entrants.size(); index += 2) {
            long home = entrants.get(index);
            long away = entrants.get(index + 1);
            if (format.full()) {
                plans.insertFixture(season, competition, format, next, index / 2 + 1, date, home, away);
            } else {
                calendar.insertNationalCupFixture(season, competition, next, index / 2 + 1, date, home, away);
            }
        }
    }

    private LocalDate findNextRoundDate(long seasonId, LocalDate roundDate) {
        LocalDate candidate = roundDate.plusWeeks(WEEKS_BETWEEN_ROUNDS)
                .with(TemporalAdjusters.nextOrSame(DayOfWeek.WEDNESDAY));

        while (calendar.hasFixtureOnDate(seasonId, candidate)) {
            candidate = candidate.plusWeeks(1);
        }

        return candidate;
    }
}
