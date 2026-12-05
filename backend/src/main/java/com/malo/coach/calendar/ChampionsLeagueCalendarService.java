package com.malo.coach.calendar;

import com.malo.coach.calendar.ChampionsLeagueCalendarRepository.Matchday;
import com.malo.coach.calendar.ChampionsLeagueCalendarRepository.Participant;
import com.malo.coach.calendar.ChampionsLeagueCalendarRepository.Plan;
import com.malo.coach.club.Club;
import com.malo.coach.club.EuropeanChoice;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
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
    private final CareerOpponentRosterRepository rosterStore;
    private final CareerOpponentRosterService opponents;
    private final ChampionsLeagueCalendarRepository european;
    private final ChampionsLeagueRankings rankings;
    private final ChampionsLeagueDrawService draws;
    private final boolean enabled;

    ChampionsLeagueCalendarService(CareerCalendarRepository calendar, CareerOpponentRosterRepository rosterStore,
                                  CareerOpponentRosterService opponents, ChampionsLeagueCalendarRepository european,
                                  ChampionsLeagueRankings rankings, ChampionsLeagueDrawService draws,
                                  @Value("${coach.champions-league.enabled:${COACH_CHAMPIONS_LEAGUE_ENABLED:true}}") boolean enabled) {
        this.calendar = calendar;
        this.rosterStore = rosterStore;
        this.opponents = opponents;
        this.european = european;
        this.rankings = rankings;
        this.draws = draws;
        this.enabled = enabled;
    }

    boolean enabled() {
        return enabled;
    }

    void startSeason(Club club, long seasonId, boolean firstSeason) {
        boolean choseChampionsLeague = club.getEuropeanChoice() == EuropeanChoice.CHAMPIONS_LEAGUE;
        if (!enabled || (firstSeason && !choseChampionsLeague)) return;
        // Une ancienne carrière de la Ligue pilote peut n'avoir aucun adversaire relié au catalogue.
        if (!firstSeason && calendar.findRealOpponentIds(seasonId).isEmpty()) return;
        var divisions = rankings.firstDivisions();
        Long domestic = divisions.get(club.getCountry().strip().toLowerCase(Locale.ROOT));
        if (domestic == null || divisions.size() != 5) {
            throw new IllegalStateException("Les cinq championnats européens du catalogue sont requis.");
        }
        prepare(seasonId, domestic, Set.copyOf(divisions.values()), choseChampionsLeague,
                Map.of(), ThreadLocalRandom.current());
        european.activate(seasonId);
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
        boolean participates = season.previousId() == null ? initialParticipation : qualifies(season.previousId());
        var reference = european.findRankings(seasonId);
        if (reference.isEmpty()) {
            var source = season.previousId() == null ? sportingRankings
                    : Map.of(domesticLeagueId, calendar.findRankedRealLeagueClubs(season.previousId()));
            boolean useInitialReference = season.previousId() == null && sportingRankings.isEmpty();
            reference = rankings.resolve(clubId, season.country(), domesticLeagueId, leagues, source,
                    useInitialReference, random);
            european.insertRankings(seasonId, reference);
        }
        var draw = draws.prepare(domesticLeagueId, participates, reference, random);

        var realClubs = draw.participants().stream().filter(p -> !p.playerControlled())
                .map(ChampionsLeagueDrawService.Participant::realClubId).toList();
        var realTeams = opponents.createTeams(seasonId, realClubs);
        Map<Long, Long> teamByRealClub = new HashMap<>();
        for (int index = 0; index < realClubs.size(); index++) {
            teamByRealClub.put(realClubs.get(index), realTeams.get(index));
        }
        var participants = draw.participants().stream()
                .map(p -> new Participant(p.playerControlled() ? season.playerTeamId() : teamByRealClub.get(p.realClubId()),
                        p.leagueId(), p.realClubId())).toList();
        Map<ChampionsLeagueDrawService.Participant, Long> teamIds = new HashMap<>();
        for (int index = 0; index < participants.size(); index++) {
            teamIds.put(draw.participants().get(index), participants.get(index).teamId());
        }

        var dates = planMatchdays(season.startsOn(), european.occupiedDates(seasonId));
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

    private boolean qualifies(long previousSeasonId) {
        if (!calendar.isSeasonCompleted(previousSeasonId)) {
            throw new IllegalStateException("La saison précédente doit être terminée pour déterminer la qualification.");
        }
        return calendar.findPilotLeagueStandings(previousSeasonId).stream()
                .filter(CareerLeagueStanding::playerControlled)
                .findFirst().orElseThrow().position() <= 4;
    }

    private static List<Matchday> planMatchdays(LocalDate startsOn, Set<LocalDate> occupied) {
        // Le championnat se joue le samedi et les tours de coupe nationale le mercredi.
        LocalDate date = startsOn.with(TemporalAdjusters.nextOrSame(DayOfWeek.TUESDAY));
        List<Matchday> days = new ArrayList<>();
        for (int round = 1; round <= 13; round++) {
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
