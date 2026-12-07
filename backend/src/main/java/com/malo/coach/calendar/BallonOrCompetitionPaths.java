package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

@Component
class BallonOrCompetitionPaths {
    private final CareerCalendarRepository calendar;
    private final CareerSeasonReportRepository reports;
    private final CareerForeignLeagueSimulator foreign;
    private final ChampionsLeaguePlayService european;

    BallonOrCompetitionPaths(CareerCalendarRepository calendar, CareerSeasonReportRepository reports,
            CareerForeignLeagueSimulator foreign, ChampionsLeaguePlayService european) {
        this.calendar = calendar;
        this.reports = reports;
        this.foreign = foreign;
        this.european = european;
    }

    View read(long club, long season, BallonOrSnapshotRepository.View award) {
        if (award.snapshot() == null) return view(award, Map.of());
        return read(club, season, award, calendar.findPilotLeagueStandings(season), reports.findCupWinner(season));
    }

    View read(long club, long season, BallonOrSnapshotRepository.View award,
            List<CareerLeagueStanding> domesticStandings, Optional<CareerSeasonReportRepository.CupWinner> cupWinner) {
        if (award.snapshot() == null) return view(award, Map.of());

        var paths = new LinkedHashMap<Long, List<Path>>();
        for (var place : award.snapshot().podium()) {
            paths.putIfAbsent(place.teamId(), new ArrayList<>());
        }

        String leagueName = calendar.findLeagueName(season);
        for (var row : domesticStandings) {
            if (row.played() > 0) add(paths, row.teamId(), new Path("PILOT_LEAGUE", leagueName, row.position(), null));
        }
        addForeignLeagues(club, season, paths);

        cupWinner.ifPresent(winner -> {
            int teams = reports.findCupTeamCount(season);
            var format = NationalCupFormat.forTeams(teams);
            for (var team : reports.findOfficialCupRounds(season)) {
                var finish = switch (format.phase(team.round())) {
                    case PRELIMINARY -> Finish.PRELIMINARY;
                    case ROUND_OF_16 -> Finish.ROUND_OF_16;
                    case QUARTER_FINAL -> Finish.QUARTER_FINAL;
                    case SEMI_FINAL -> Finish.SEMI_FINAL;
                    case FINAL -> winner.teamId() == team.teamId() ? Finish.WINNER : Finish.FINALIST;
                };
                add(paths, team.teamId(), new Path("NATIONAL_CUP", "Coupe nationale", null, finish));
            }
        });

        european.find(season).ifPresent(league -> league.knockout().ifPresent(bracket ->
                addEuropean(paths, "CHAMPIONS_LEAGUE", "Ligue des champions", bracket,
                        league.teams().stream().map(ChampionsLeaguePhaseService.Team::id).toList(), Finish.LEAGUE_PHASE)));
        european.findEuropa(season).ifPresent(league ->
                addEuropean(paths, "EUROPA_LEAGUE", "Ligue Europa", league.knockout(),
                        league.teams().stream().map(ChampionsLeaguePhaseService.Team::id).toList(), null));

        paths.replaceAll((team, results) -> List.copyOf(results));
        return view(award, Map.copyOf(paths));
    }

    private void addForeignLeagues(long club, long season, Map<Long, List<Path>> paths) {
        var editions = new HashMap<Long, Map<Long, Integer>>();
        for (var team : reports.findForeignLeagueTeams(season)) {
            if (!paths.containsKey(team.teamId())) continue;
            var positions = editions.computeIfAbsent(team.leagueId(), league ->
                    foreign.findCompleteScoreStandings(club, season, league).stream().collect(
                            Collectors.toMap(ForeignLeagueTable.Standing::clubId, ForeignLeagueTable.Standing::position)));
            var position = positions.get(team.realClubId());
            if (position != null) add(paths, team.teamId(), new Path(team.code(), team.name(), position, null));
        }
    }

    private static void addEuropean(Map<Long, List<Path>> paths, String code, String name,
            ChampionsLeagueKnockout.Bracket bracket, List<Long> participants, Finish openingPhase) {
        if (bracket.champion().isEmpty()) return;

        var finishes = new HashMap<Long, Finish>();
        if (openingPhase != null) participants.forEach(team -> finishes.put(team, openingPhase));
        for (var tie : bracket.ties()) {
            var match = tie.matches().getFirst();
            var finish = switch (tie.round()) {
                case ROUND_OF_16 -> Finish.ROUND_OF_16;
                case QUARTER_FINAL -> Finish.QUARTER_FINAL;
                case SEMI_FINAL -> Finish.SEMI_FINAL;
                case FINAL -> Finish.FINALIST;
            };
            finishes.merge(match.home().teamId(), finish, BallonOrCompetitionPaths::laterRound);
            finishes.merge(match.away().teamId(), finish, BallonOrCompetitionPaths::laterRound);
        }
        finishes.put(bracket.champion().orElseThrow().teamId(), Finish.WINNER);
        finishes.forEach((team, finish) -> add(paths, team, new Path(code, name, null, finish)));
    }

    private static Finish laterRound(Finish current, Finish next) {
        return current.compareTo(next) >= 0 ? current : next;
    }

    private static void add(Map<Long, List<Path>> paths, long team, Path result) {
        var teamPaths = paths.get(team);
        if (teamPaths != null) teamPaths.add(result);
    }

    private static View view(BallonOrSnapshotRepository.View award, Map<Long, List<Path>> paths) {
        return new View(award.status(), award.snapshot(), award.historicalWinner(), paths);
    }

    enum Finish { LEAGUE_PHASE, PRELIMINARY, ROUND_OF_16, QUARTER_FINAL, SEMI_FINAL, FINALIST, WINNER }

    record Path(String code, String name, Integer position, Finish finish) {}

    record View(String status, BallonOrSnapshotRepository.Snapshot snapshot,
            BallonOrSnapshotRepository.HistoricalWinner historicalWinner, Map<Long, List<Path>> clubPaths) {}
}
