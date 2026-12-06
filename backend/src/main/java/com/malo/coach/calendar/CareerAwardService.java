package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.malo.coach.calendar.CareerAwardRepository.Candidate;
import com.malo.coach.calendar.CareerMatchPerformanceRepository.Match;
import org.springframework.stereotype.Component;

@Component
class CareerAwardService {

    private final CareerAwardRepository awards;
    private final CareerCalendarRepository calendar;
    private final CareerSeasonReportRepository reports;
    private final InternationalBallonOrRepository international;

    CareerAwardService(CareerAwardRepository awards, CareerCalendarRepository calendar,
            CareerSeasonReportRepository reports, InternationalBallonOrRepository international) {
        this.awards = awards;
        this.calendar = calendar;
        this.reports = reports;
        this.international = international;
    }

    LeagueProgress leagueProgress(Match match, LocalDate seasonStart) {
        var monthStart = match.date().withDayOfMonth(1);
        var month = awards.period(match.season(), match.competition(), monthStart, monthStart.plusMonths(1));
        var result = new ArrayList<Granted>();
        if (month.closed() && month.covered()) {
            grant(match.season(), match.code(), "month", monthStart, month.lastDate(),
                    awards.rankings(match.season(), match.competition(), monthStart, monthStart.plusMonths(1),
                            null, null, false, 1, 60, false), result);
        }

        var seasonEnd = seasonStart.plusYears(1);
        var league = awards.period(match.season(), match.competition(), seasonStart, seasonEnd);
        if (league.closed() && league.covered()) {
            grant(match.season(), match.code(), "player-of-season", seasonStart, league.lastDate(),
                    awards.rankings(match.season(), match.competition(), seasonStart, seasonEnd,
                            null, null, false, 2, 120, false), result);
            grant(match.season(), match.code(), "top-scorer", seasonStart, league.lastDate(),
                    awards.rankings(match.season(), match.competition(), seasonStart, seasonEnd,
                            null, null, false, 1, 0, true), result);
        }
        return new LeagueProgress(league.closed(), league.lastDate(), List.copyOf(result));
    }

    List<Granted> nextSeason(long season, LocalDate seasonStart, LocalDate awardedOn) {
        if (awards.hasBallonOr(season)) return List.of();
        var period = awards.period(season, null, seasonStart, awardedOn);
        var result = new ArrayList<Granted>();
        if (period.closed() && period.covered()) {
            Long champion = calendar.findPilotLeagueStandings(season).stream().findFirst()
                    .map(CareerLeagueStanding::teamId).orElse(null);
            Long cupWinner = reports.findCupWinner(season)
                    .map(CareerSeasonReportRepository.CupWinner::teamId).orElse(null);
            grant(season, "ALL", "ballon-or", seasonStart, awardedOn,
                    awards.rankings(season, null, seasonStart, awardedOn, champion, cupWinner,
                            true, 2, 120, false), result);
        }
        return result;
    }

    Optional<Granted> internationalBallonOr(long club, long season, LocalDate start, LocalDate awardedOn,
            Map<Long, Long> foreignWinners) {
        if (awards.hasBallonOr(season)) return Optional.empty();
        Long league = calendar.findPilotLeagueStandings(season).stream().findFirst()
                .map(CareerLeagueStanding::teamId).orElse(null);
        Long cup = reports.findCupWinner(season).map(CareerSeasonReportRepository.CupWinner::teamId).orElse(null);
        var candidates = international.candidates(club, season, league, cup, foreignWinners);
        if (candidates.isEmpty()) return Optional.empty();
        var podium = InternationalBallonOr.rank(candidates.orElseThrow()).stream().limit(3).map(rank -> {
            var entry = rank.entry();
            return new Candidate(entry.teamId(), entry.team(), entry.number(), entry.name(), entry.position(),
                    entry.appearances(), entry.goals(), entry.cleanSheets(), Math.round(entry.score().total()),
                    entry.cupAppearances(), entry.cupGoals(), entry.saves());
        }).toList();
        var grants = new ArrayList<Granted>();
        grant(season, "ALL", "ballon-or", start, awardedOn, podium, grants);
        return grants.stream().findFirst();
    }

    private void grant(long season, String scope, String type, LocalDate period, LocalDate date,
            List<Candidate> ranking, List<Granted> result) {
        if (!ranking.isEmpty() && awards.insert(season, scope, type, period, date, ranking.getFirst())) {
            result.add(new Granted(season, scope, type, period, date, List.copyOf(ranking)));
        }
    }

    record LeagueProgress(boolean closed, LocalDate lastDate, List<Granted> grants) {
    }

    record Granted(long season, String scope, String type, LocalDate period, LocalDate date,
            List<Candidate> ranking) {

        Candidate winner() {
            return ranking.getFirst();
        }
    }
}
