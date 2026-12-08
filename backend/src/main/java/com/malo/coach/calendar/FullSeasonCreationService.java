package com.malo.coach.calendar;

import com.malo.coach.club.Club;
import com.malo.coach.club.EuropeanChoice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

@Service
class FullSeasonCreationService {
    private static final long PLAYER_IDENTITY = 0;

    private final CareerCalendarRepository calendar;
    private final FullSeasonParticipants participants;
    private final CareerOpponentRosterService opponents;
    private final NationalCupRoundService cup;
    private final ChampionsLeagueCalendarService european;

    FullSeasonCreationService(CareerCalendarRepository calendar, FullSeasonParticipants participants,
            CareerOpponentRosterService opponents, NationalCupRoundService cup, ChampionsLeagueCalendarService european) {
        this.calendar = calendar;
        this.participants = participants;
        this.opponents = opponents;
        this.cup = cup;
        this.european = european;
    }

    Preparation prepare(Club club, CareerCalendarRepository.SeasonIdentity previous, boolean fictitious) {
        var selection = participants.select(club.getCountry());
        int year = previous == null ? CareerSeasonService.PILOT_START.getYear() : previous.startsOn().getYear() + 1;
        var plan = new SeasonCalendarPlanner().plan(year, selection.domesticParticipants().size());
        var format = SportingSeasonFormat.forPlan(plan);
        if (previous != null && previous.format().full() && previous.format() != format) {
            throw new IllegalStateException("Le format sportif du championnat a changé.");
        }
        var historical = previous != null && previous.format().full() ? Map.<Long, List<Long>>of()
                : european.historicalReference(club.getId(), club.getCountry(), selection, ThreadLocalRandom.current());
        if ((fictitious || previous == null) && (european.enabled() || european.europaEnabled())) {
            var choice = previous == null ? Optional.ofNullable(club.getEuropeanChoice()).orElse(EuropeanChoice.NONE)
                    : EuropeanQualification.choiceForPosition(calendar.findPilotLeagueStandings(previous.id()).stream()
                            .filter(CareerLeagueStanding::playerControlled).findFirst().orElseThrow().position());
            EuropeanQualification.validateHistoricalCapacity(selection.domesticLeagueId(), historical, choice);
        }
        return new Preparation(selection, plan, cupRanking(previous, selection, historical), historical);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    long create(String ownerEmail, Club club, Preparation preparation) {
        var selection = preparation.selection();
        var plan = preparation.plan();
        var random = ThreadLocalRandom.current();
        long season = calendar.insertSeason(club.getId(), plan.startsOn(), SportingSeasonFormat.forPlan(plan));
        long league = calendar.insertCompetition(season, "PILOT_LEAGUE",
                calendar.catalogLeagueName(selection.domesticLeagueId()));
        long playerTeam = calendar.insertTeam(season, club.getName(), true);
        var teams = new HashMap<Long, Long>();
        teams.put(PLAYER_IDENTITY, playerTeam);
        var realTeams = opponents.createTeams(season, selection.domesticOpponents());
        for (int i = 0; i < realTeams.size(); i++) {
            teams.put(selection.domesticOpponents().get(i), realTeams.get(i));
        }
        var leagueTeams = new ArrayList<>(realTeams);
        leagueTeams.addFirst(playerTeam);
        var schedule = new LeagueScheduleGenerator().generate(leagueTeams);
        calendar.insertFixtures(season, league, plan.dates(SeasonCalendarPlan.Competition.LEAGUE), schedule);
        var cupRanking = preparation.cupRanking().stream().map(teams::get).toList();
        cup.initializeFullCup(ownerEmail, season, cupRanking, plan.dates(SeasonCalendarPlan.Competition.NATIONAL_CUP), random);
        european.prepareFullSeason(club, season, plan, selection, preparation.historical(), random);
        return season;
    }

    private List<Long> cupRanking(CareerCalendarRepository.SeasonIdentity previous,
            FullSeasonParticipants.Selection selection, Map<Long, List<Long>> historical) {
        var allowed = new HashSet<>(selection.domesticOpponents());
        allowed.add(PLAYER_IDENTITY);
        var ranking = new ArrayList<Long>();
        if (previous != null) {
            calendar.findRankedLeagueIdentities(previous.id()).stream().filter(allowed::remove).forEach(ranking::add);
            if (previous.format().full()) {
                if (!allowed.isEmpty()) throw new IllegalStateException("Le classement complet précédent est incomplet.");
                return List.copyOf(ranking);
            }
        }
        historical.get(selection.domesticLeagueId()).stream().filter(allowed::remove).forEach(ranking::add);
        selection.domesticOpponents().stream().filter(allowed::remove).forEach(ranking::add);
        if (allowed.remove(PLAYER_IDENTITY)) ranking.add(PLAYER_IDENTITY);
        return List.copyOf(ranking);
    }

    record Preparation(FullSeasonParticipants.Selection selection, SeasonCalendarPlan plan, List<Long> cupRanking,
            Map<Long, List<Long>> historical) {
    }
}
