package com.malo.coach.calendar;

import java.util.OptionalDouble;

import com.malo.coach.club.Club;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class CareerSupporterService {
    private final JdbcTemplate jdbc;
    private final CareerCalendarRepository calendar;
    private final CareerSeasonReportRepository reports;

    CareerSupporterService(JdbcTemplate jdbc, CareerCalendarRepository calendar,
            CareerSeasonReportRepository reports) {
        this.jdbc = jdbc;
        this.calendar = calendar;
        this.reports = reports;
    }

    // Called for a newly official fixture with the managed club already locked.
    void afterMatch(Club club, long fixtureId, CareerCalendarRepository.PlayableFixture fixture) {
        var competition = SupporterCompetition.valueOf(fixture.competitionCode());
        var pilotRating = PilotOpponentCatalog.findRating(fixture.opponentName());
        var rating = pilotRating.isPresent() ? OptionalDouble.of(pilotRating.getAsInt()) : OptionalDouble.empty();
        boolean atHome = fixture.playerAtHome();
        int delta = competition.matchDelta(
                atHome ? fixture.homeGoals() : fixture.awayGoals(),
                atHome ? fixture.awayGoals() : fixture.homeGoals(),
                atHome ? fixture.homePenalties() : fixture.awayPenalties(),
                atHome ? fixture.awayPenalties() : fixture.homePenalties(),
                rating);
        record(club, fixtureId, null, delta);

        boolean wonTitle = switch (competition) {
            case PILOT_LEAGUE -> calendar.isCompetitionCompleted(fixture.competitionId())
                    && calendar.findPilotLeagueStandings(fixture.seasonId()).stream().findFirst()
                            .filter(CareerLeagueStanding::playerControlled).isPresent();
            case NATIONAL_CUP -> fixture.round() == 3 && reports.findCupWinner(fixture.seasonId())
                    .filter(CareerSeasonReportRepository.CupWinner::playerControlled).isPresent();
            case EUROPA_LEAGUE, CHAMPIONS_LEAGUE -> false;
        };
        if (wonTitle) {
            record(club, null, fixture.competitionId(), competition.trophyBonus());
        }
    }

    private void record(Club club, Long fixtureId, Long trophyCompetitionId, int delta) {
        int appliedDelta = (int) Math.max(delta, -club.getSupportersCount());
        int inserted = jdbc.update("""
                INSERT INTO club_supporter_events
                    (club_id, fixture_id, trophy_competition_id, requested_delta, applied_delta)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT DO NOTHING
                """, club.getId(), fixtureId, trophyCompetitionId, delta, appliedDelta);
        if (inserted == 1) {
            club.applySupporterChange(appliedDelta);
        }
    }
}
