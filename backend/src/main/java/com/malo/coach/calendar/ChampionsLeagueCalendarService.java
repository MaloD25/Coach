package com.malo.coach.calendar;

import com.malo.coach.calendar.ChampionsLeagueCalendarRepository.Matchday;
import com.malo.coach.calendar.ChampionsLeagueCalendarRepository.Participant;
import com.malo.coach.calendar.ChampionsLeagueCalendarRepository.Plan;
import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;
import com.malo.coach.club.EuropeanChoice;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

@Service
class ChampionsLeagueCalendarService {
    private final CareerCalendarRepository calendar;
    private final ClubRepository clubs;
    private final FullSeasonParticipants fullParticipants;
    private final NationalCupPlanRepository cupPlans;
    private final CareerOpponentRosterRepository rosterStore;
    private final CareerOpponentRosterService opponents;
    private final ChampionsLeagueCalendarRepository european;
    private final ChampionsLeagueRankings rankings;
    private final ChampionsLeagueDrawService draws;
    private final CareerForeignLeagueSimulator foreignLeagues;
    private final boolean enabled;
    private final boolean europaEnabled;

    ChampionsLeagueCalendarService(CareerCalendarRepository calendar, CareerOpponentRosterRepository rosterStore,
            CareerOpponentRosterService opponents, ChampionsLeagueCalendarRepository european,
            ChampionsLeagueRankings rankings, ChampionsLeagueDrawService draws, CareerForeignLeagueSimulator foreignLeagues,
            ClubRepository clubs, FullSeasonParticipants fullParticipants, NationalCupPlanRepository cupPlans,
            @Value("${coach.champions-league.enabled:${COACH_CHAMPIONS_LEAGUE_ENABLED:true}}") boolean enabled,
            @Value("${coach.europa-league.enabled:${COACH_EUROPA_LEAGUE_ENABLED:true}}") boolean europaEnabled) {
        this.calendar = calendar;
        this.clubs = clubs;
        this.fullParticipants = fullParticipants;
        this.cupPlans = cupPlans;
        this.rosterStore = rosterStore;
        this.opponents = opponents;
        this.european = european;
        this.rankings = rankings;
        this.draws = draws;
        this.foreignLeagues = foreignLeagues;
        this.enabled = enabled;
        this.europaEnabled = europaEnabled;
    }

    boolean enabled() {
        return enabled;
    }

    boolean europaEnabled() {
        return europaEnabled;
    }

    void startSeason(Club club, long seasonId, boolean firstSeason) {
        boolean choseChampionsLeague = club.getEuropeanChoice() == EuropeanChoice.CHAMPIONS_LEAGUE;
        boolean startChampionsLeague = enabled && (!firstSeason || choseChampionsLeague);
        if (!startChampionsLeague && !europaEnabled)
            return;
        // Une ancienne carrière de la Ligue pilote peut n'avoir aucun adversaire relié
        // au catalogue.
        if (!firstSeason && calendar.findRealOpponentIds(seasonId).isEmpty())
            return;
        var divisions = rankings.firstDivisions();
        Long domestic = divisions.get(club.getCountry().strip().toLowerCase(Locale.ROOT));
        if (domestic == null || divisions.size() != 5) {
            throw new IllegalStateException("Les cinq championnats européens du catalogue sont requis.");
        }
        var leagues = Set.copyOf(divisions.values());
        var random = ThreadLocalRandom.current();
        if (startChampionsLeague) {
            prepare(seasonId, domestic, leagues, choseChampionsLeague, Map.of(), random);
            european.activate(seasonId);
        }
        if (europaEnabled) {
            prepareEuropa(seasonId, domestic, leagues, club.getEuropeanChoice(), random);
        }
    }

    @Transactional
    void prepareFullSeason(String ownerEmail, long seasonId, SeasonCalendarPlan plan, RandomGenerator random) {
        var club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                .orElseThrow(() -> new IllegalArgumentException("Club introuvable."));
        var selection = fullParticipants.select(club.getCountry());
        prepareFullSeason(club, seasonId, plan, selection, null, random);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void prepareFullSeason(Club club, long seasonId, SeasonCalendarPlan plan,
            FullSeasonParticipants.Selection selection, Map<Long, List<Long>> historical, RandomGenerator random) {
        var owned = calendar.findSeasonForClub(club.getId(), seasonId)
                .orElseThrow(() -> new IllegalArgumentException("Saison introuvable pour ce club."));
        new SeasonCalendarValidator().validate(plan);
        if (owned.format() != SportingSeasonFormat.forPlan(plan) || !owned.startsOn().equals(plan.startsOn())) {
            throw new IllegalArgumentException("Le plan européen ne correspond pas à la saison.");
        }
        var c1Dates = reservedMatchdays(plan, SeasonCalendarPlan.Competition.CHAMPIONS_LEAGUE);
        var c3Dates = reservedMatchdays(plan, SeasonCalendarPlan.Competition.EUROPA_LEAGUE);
        if (reuseFullEditions(seasonId, c1Dates, c3Dates)) return;

        var season = european.season(seasonId);
        if (season.superseded() || season.played()) {
            throw new IllegalStateException("La planification européenne exige une saison courante encore non jouée.");
        }
        if (!enabled && !europaEnabled) return;
        validateDomesticCalendar(seasonId, plan, selection);
        long domestic = selection.domesticLeagueId();
        var reference = fullReference(club.getId(), season, selection, historical, random);
        var choice = Optional.ofNullable(club.getEuropeanChoice()).orElse(EuropeanChoice.NONE);
        var allocation = season.previousId() == null
                ? EuropeanQualification.firstSeason(domestic, reference, choice, random)
                : EuropeanQualification.laterSeason(domestic, reference, officialPosition(season.previousId()), random);

        european.insertRankings(seasonId, reference);
        if (enabled) {
            var draw = draws.prepare(domestic, allocation.championsLeague().stream()
                    .anyMatch(p -> p.realClubId() == null), reference, random);
            persistChampionsLeague(seasonId, season.playerTeamId(), draw, c1Dates);
            european.activate(seasonId);
        }
        if (europaEnabled) {
            persistEuropa(seasonId, season.playerTeamId(), allocation.extraLeagueId(),
                    allocation.europaLeague(), c3Dates, random);
        }
    }

    static List<Matchday> reservedMatchdays(SeasonCalendarPlan plan, SeasonCalendarPlan.Competition competition) {
        return plan.slots(competition).stream()
                .map(slot -> new Matchday(slot.round(), slot.phase().name(), slot.leg(), slot.date())).toList();
    }

    private boolean reuseFullEditions(long seasonId, List<Matchday> c1Dates, List<Matchday> c3Dates) {
        var champions = european.findCompetition(seasonId).map(european::load);
        var europa = european.findCompetition(seasonId, ChampionsLeagueCalendarRepository.EUROPA).map(european::load);
        if (champions.isEmpty() && europa.isEmpty()) return false;
        if (!cupPlans.hasFullCup(seasonId) || champions.isPresent() != enabled || europa.isPresent() != europaEnabled
                || champions.filter(edition -> !edition.matchdays().equals(c1Dates)).isPresent()
                || europa.filter(edition -> !edition.matchdays().equals(c3Dates)).isPresent()) {
            throw new IllegalStateException("Les éditions européennes enregistrées ne correspondent pas au plan complet.");
        }
        EuropeanQualification.requireExclusive(qualificationParticipants(champions), qualificationParticipants(europa));
        return true;
    }

    private static List<EuropeanQualification.Participant> qualificationParticipants(Optional<Plan> edition) {
        return edition.stream().flatMap(plan -> plan.participants().stream())
                .map(p -> new EuropeanQualification.Participant(p.leagueId(), p.realClubId())).toList();
    }

    private void validateDomesticCalendar(long seasonId, SeasonCalendarPlan plan, FullSeasonParticipants.Selection selection) {
        var leagueDates = plan.dates(SeasonCalendarPlan.Competition.LEAGUE);
        int teams = plan.format().teams();
        var fixtures = calendar.findLeagueMatches(seasonId);
        if (teams != selection.domesticParticipants().size()
                || !Set.copyOf(calendar.findRealOpponentIds(seasonId)).equals(Set.copyOf(selection.domesticOpponents()))
                || fixtures.size() != leagueDates.size() * teams / 2
                || fixtures.stream().anyMatch(f -> f.round() < 1 || f.round() > leagueDates.size()
                        || !f.scheduledOn().equals(leagueDates.get(f.round() - 1)))
                || !cupPlans.datesForSeason(seasonId, teams).equals(plan.dates(SeasonCalendarPlan.Competition.NATIONAL_CUP))) {
            throw new IllegalStateException("Les inscrits et les dates nationales doivent correspondre au plan complet.");
        }
        var byRound = fixtures.stream().collect(java.util.stream.Collectors.groupingBy(CareerMatch::round,
                java.util.stream.Collectors.counting()));
        if (byRound.size() != leagueDates.size() || byRound.values().stream().anyMatch(count -> count != teams / 2)) {
            throw new IllegalStateException("Le calendrier de championnat complet contient des journées incomplètes.");
        }
    }

    private Map<Long, List<Long>> fullReference(long clubId, ChampionsLeagueCalendarRepository.Season season,
            FullSeasonParticipants.Selection selection, Map<Long, List<Long>> historical, RandomGenerator random) {
        long domestic = selection.domesticLeagueId();
        var divisions = selection.eligibleRealClubIdsByLeague().keySet();
        if (season.previousId() == null) {
            return historical == null ? historicalReference(clubId, season.country(), selection, random) : historical;
        }

        long previous = season.previousId();
        var previousSeason = calendar.findSeasonForClub(clubId, previous).orElseThrow();
        if (!calendar.isSeasonCompleted(previous)) {
            throw new IllegalStateException("La référence doit provenir d'une saison terminée.");
        }
        var official = new HashMap<>(foreignLeagues.officialRankings(clubId, previous, domestic, divisions));
        official.put(domestic, calendar.findRankedRealLeagueClubs(previous));
        if (!previousSeason.format().full()) {
            var fallback = historical == null ? historicalReference(clubId, season.country(), selection, random) : historical;
            return divisions.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                    division -> division, division -> orderedEligible(
                            official.getOrDefault(division, List.of()), fallback.get(division),
                            selection.eligibleRealClubIdsByLeague().get(division))));
        }
        var eligible = EuropeanQualification.eligibleRankings(selection, official);
        if (eligible.entrySet().stream().anyMatch(entry ->
                entry.getValue().size() != selection.eligibleRealClubIdsByLeague().get(entry.getKey()).size())) {
            throw new IllegalStateException("Les classements officiels de la saison complète sont incomplets.");
        }
        return eligible;
    }

    Map<Long, List<Long>> historicalReference(long clubId, String country, FullSeasonParticipants.Selection selection,
            RandomGenerator random) {
        return EuropeanQualification.eligibleRankings(selection, rankings.resolve(clubId, country,
                selection.domesticLeagueId(), selection.eligibleRealClubIdsByLeague().keySet(), Map.of(), true, random));
    }

    private static List<Long> orderedEligible(List<Long> official, List<Long> historical, List<Long> eligible) {
        var allowed = Set.copyOf(eligible);
        return java.util.stream.Stream.concat(official.stream(), historical.stream())
                .filter(allowed::contains).distinct().toList();
    }

    // Appelé dans la transaction de création de saison, sous le verrou du club.
    private void prepareEuropa(long seasonId, long domestic, Set<Long> leagues, EuropeanChoice choice,
            RandomGenerator random) {
        if (european.findCompetition(seasonId, ChampionsLeagueCalendarRepository.EUROPA).isPresent())
            return;
        var season = european.season(seasonId);
        if (season.superseded() || season.played())
            return;
        long clubId = rosterStore.lockCareerForSeason(seasonId).orElseThrow();
        var reference = reference(seasonId, clubId, season, domestic, leagues, Map.of(), random);
        var allocation = season.previousId() == null
                ? EuropeanQualification.firstSeason(domestic, reference,
                        choice == null ? EuropeanChoice.NONE : choice, random)
                : EuropeanQualification.laterSeason(domestic, reference, officialPosition(season.previousId()), random);
        var qualified = allocation.europaLeague();
        european.findCompetition(seasonId).map(european::load).ifPresent(plan -> {
            var champions = plan.participants().stream()
                    .map(p -> new EuropeanQualification.Participant(p.leagueId(), p.realClubId())).toList();
            if (qualified.stream().anyMatch(champions::contains)) {
                throw new IllegalStateException("Les qualifications européennes enregistrées se chevauchent.");
            }
        });

        persistEuropa(seasonId, season.playerTeamId(), allocation.extraLeagueId(), qualified,
                planMatchdays(season.startsOn(), european.occupiedDates(seasonId), DayOfWeek.THURSDAY, 7), random);
    }

    private void persistEuropa(long seasonId, long playerTeamId, long extraLeagueId,
            List<EuropeanQualification.Participant> qualified, List<Matchday> dates, RandomGenerator random) {
        var realIds = qualified.stream().map(EuropeanQualification.Participant::realClubId)
                .filter(java.util.Objects::nonNull).toList();
        var teamIds = opponents.createTeams(seasonId, realIds).iterator();
        var participants = qualified.stream().map(p -> new Participant(
                p.realClubId() == null ? playerTeamId : teamIds.next(), p.leagueId(), p.realClubId()))
                .toList();
        long id = european.insertCompetition(seasonId, ChampionsLeagueCalendarRepository.EUROPA,
                "Ligue Europa", extraLeagueId);
        european.insertParticipants(seasonId, id, participants);
        european.insertMatchdays(id, dates);
        var teams = european.teams(id).stream().map(ChampionsLeaguePlayService::unseeded).toList();
        var draw = ChampionsLeagueKnockout.draw(teams, random);
        new ChampionsLeagueKnockout().build(draw, List.of()).ties()
                .forEach(tie -> tie.matches().forEach(match -> european.insertKnockoutFixture(seasonId, id,
                        ChampionsLeaguePlayService.roundNumber(match.key()), match)));
        european.activate(seasonId, ChampionsLeagueCalendarRepository.EUROPA);
    }

    @Transactional
    Plan prepare(long seasonId, long domesticLeagueId, Set<Long> leagues, boolean initialParticipation,
            Map<Long, List<Long>> sportingRankings, RandomGenerator random) {
        long clubId = rosterStore.lockCareerForSeason(seasonId)
                .orElseThrow(() -> new IllegalArgumentException("Saison de carrière inconnue."));
        var existing = european.findCompetition(seasonId);
        if (existing.isPresent()) {
            return european.load(existing.orElseThrow());
        }

        var season = european.season(seasonId);
        if (season.superseded() || season.played()) {
            throw new IllegalStateException("La planification européenne exige une saison courante encore non jouée.");
        }
        boolean participates = season.previousId() == null ? initialParticipation
                : officialPosition(season.previousId()) <= 4;
        var reference = reference(seasonId, clubId, season, domesticLeagueId, leagues, sportingRankings, random);
        var draw = draws.prepare(domesticLeagueId, participates, reference, random);

        return persistChampionsLeague(seasonId, season.playerTeamId(), draw,
                planMatchdays(season.startsOn(), european.occupiedDates(seasonId), DayOfWeek.TUESDAY, 1));
    }

    private Plan persistChampionsLeague(long seasonId, long playerTeamId, ChampionsLeagueDrawService.Draw draw,
            List<Matchday> dates) {
        var realClubs = draw.participants().stream().filter(p -> !p.playerControlled())
                .map(ChampionsLeagueDrawService.Participant::realClubId).toList();
        var realTeams = opponents.createTeams(seasonId, realClubs);
        Map<Long, Long> teamByRealClub = new HashMap<>();
        for (int index = 0; index < realClubs.size(); index++) {
            teamByRealClub.put(realClubs.get(index), realTeams.get(index));
        }
        var participants = draw.participants().stream()
                .map(p -> new Participant(
                        p.playerControlled() ? playerTeamId : teamByRealClub.get(p.realClubId()),
                        p.leagueId(), p.realClubId()))
                .toList();
        Map<ChampionsLeagueDrawService.Participant, Long> teamIds = new HashMap<>();
        for (int index = 0; index < participants.size(); index++) {
            teamIds.put(draw.participants().get(index), participants.get(index).teamId());
        }

        long competitionId = european.insertCompetition(seasonId);
        european.insertParticipants(seasonId, competitionId, participants);
        european.insertMatchdays(competitionId, dates);
        european.insertLeagueFixtures(seasonId, competitionId, draw.fixtures().stream()
                .map(f -> new LeagueScheduleGenerator.Fixture(f.round(), teamIds.get(f.home()), teamIds.get(f.away())))
                .toList());
        return european.load(competitionId);
    }

    @Transactional(readOnly = true)
    Optional<Plan> find(long seasonId) {
        return european.findCompetition(seasonId).map(european::load);
    }

    private Map<Long, List<Long>> reference(long seasonId, long clubId, ChampionsLeagueCalendarRepository.Season season,
            long domestic, Set<Long> leagues, Map<Long, List<Long>> supplied,
            RandomGenerator random) {
        var stored = european.findRankings(seasonId);
        if (!stored.isEmpty())
            return stored;
        var source = supplied;
        if (season.previousId() != null) {
            long previous = season.previousId();
            var official = new HashMap<>(foreignLeagues.officialRankings(clubId, previous, domestic, leagues));
            official.put(domestic, calendar.findRankedRealLeagueClubs(previous));
            source = official;
        }
        var reference = rankings.resolve(clubId, season.country(), domestic, leagues, source,
                season.previousId() == null && supplied.isEmpty(), random);
        european.insertRankings(seasonId, reference);
        return reference;
    }

    private int officialPosition(long previousSeasonId) {
        if (!calendar.isSeasonCompleted(previousSeasonId)) {
            throw new IllegalStateException(
                    "La saison précédente doit être terminée pour déterminer la qualification.");
        }
        return calendar.findPilotLeagueStandings(previousSeasonId).stream()
                .filter(CareerLeagueStanding::playerControlled)
                .findFirst().orElseThrow().position();
    }

    private static List<Matchday> planMatchdays(LocalDate startsOn, Set<LocalDate> occupied, DayOfWeek weekday,
            int firstRound) {
        // Le championnat se joue le samedi et les tours de coupe nationale le mercredi.
        LocalDate date = startsOn.with(TemporalAdjusters.nextOrSame(weekday));
        List<Matchday> days = new ArrayList<>();
        for (int round = firstRound; round <= 13; round++) {
            while (occupied.contains(date)) {
                date = date.plusWeeks(1);
            }
            String phase = switch (round) {
                case 7, 8 -> ChampionsLeagueKnockout.Round.ROUND_OF_16.name();
                case 9, 10 -> ChampionsLeagueKnockout.Round.QUARTER_FINAL.name();
                case 11, 12 -> ChampionsLeagueKnockout.Round.SEMI_FINAL.name();
                case 13 -> ChampionsLeagueKnockout.Round.FINAL.name();
                default -> "LEAGUE";
            };
            int leg = round == 8 || round == 10 || round == 12 ? 2 : 1;
            days.add(new Matchday(round, phase, leg, date));
            date = date.plusWeeks(1);
        }
        return List.copyOf(days);
    }
}
