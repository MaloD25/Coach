package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.malo.coach.calendar.BallonOrCompetitionPaths.Finish;
import com.malo.coach.calendar.BallonOrCompetitionPaths.Path;
import com.malo.coach.calendar.ChampionsLeagueKnockout.OfficialResult;
import com.malo.coach.calendar.ChampionsLeagueKnockout.Round;
import com.malo.coach.calendar.MatchScoreSimulator.Score;
import com.malo.coach.calendar.NationalCupMatchResolver.PenaltyScore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BallonOrCompetitionPathsTest {
    private static final long CLUB = 30;
    private static final long SEASON = 40;
    private final CareerCalendarRepository calendar = mock(CareerCalendarRepository.class);
    private final CareerSeasonReportRepository reports = mock(CareerSeasonReportRepository.class);
    private final CareerForeignLeagueSimulator foreign = mock(CareerForeignLeagueSimulator.class);
    private final ChampionsLeaguePlayService european = mock(ChampionsLeaguePlayService.class);
    private final BallonOrCompetitionPaths paths = new BallonOrCompetitionPaths(calendar, reports, foreign, european);

    @Test
    void showsTheOfficialClubPathsIndependentlyOfIndividualTrophyBonuses() {
        var standings = IntStream.rangeClosed(1, 24).mapToObj(rank -> standing(rank, rank)).toList();
        var table = new ChampionsLeaguePhaseService.Table(standings, true);
        var knockout = new ChampionsLeagueKnockout();
        var scores = new ArrayList<OfficialResult>();
        var bracket = knockout.build(table, scores);
        for (var round : List.of(Round.ROUND_OF_16, Round.QUARTER_FINAL, Round.SEMI_FINAL)) {
            for (var tie : bracket.ties().stream().filter(item -> item.round() == round).toList()) {
                scores.add(new OfficialResult(tie.matches().getFirst(), new Score(0, 3), null, null));
                scores.add(new OfficialResult(tie.matches().getLast(), new Score(0, 1), null, null));
            }
            bracket = knockout.build(table, scores);
        }
        var finalMatch = bracket.ties().getLast().matches().getFirst();
        // The away side wins the final on penalties after one extra-time goal per side.
        scores.add(new OfficialResult(finalMatch, new Score(0, 0), new Score(1, 1), new PenaltyScore(4, 5)));
        bracket = knockout.build(table, scores);
        long champion = bracket.champion().orElseThrow().teamId();
        long finalist = finalMatch.home().teamId();
        assertEquals(finalMatch.away().teamId(), champion);
        var teams = standings.stream().map(row -> new ChampionsLeaguePhaseService.Team(
                row.teamId(), row.teamName(), row.playerControlled(), null)).toList();

        when(calendar.findLeagueName(SEASON)).thenReturn("Ligue 1");
        when(reports.findCupTeamCount(SEASON)).thenReturn(8);
        when(reports.findOfficialCupRounds(SEASON)).thenReturn(List.of(
                new CareerSeasonReportRepository.TeamCupRound(24, 1),
                new CareerSeasonReportRepository.TeamCupRound(finalist, 3)));
        when(reports.findForeignLeagueTeams(SEASON)).thenReturn(List.of(
                new CareerSeasonReportRepository.ForeignLeagueTeam(champion, 99, 2, "FOREIGN_LEAGUE:2", "Bundesliga")));
        when(foreign.findCompleteScoreStandings(CLUB, SEASON, 2)).thenReturn(List.of(
                new ForeignLeagueTable.Standing(1, 99, "Champion allemand", 34, 30, 2, 2, 70, 18, 52, 92)));
        when(european.find(SEASON)).thenReturn(Optional.of(
                new ChampionsLeaguePlayService.View(null, teams, List.of(), table, Optional.of(bracket))));
        var award = award(champion, finalist, 24);

        var view = paths.read(CLUB, SEASON, award, List.of(standing(2, 24), standing(3, finalist)),
                Optional.of(new CareerSeasonReportRepository.CupWinner(finalist, "Club national", false)));

        assertSame(award.snapshot(), view.snapshot());
        assertTrue(view.snapshot().podium().getFirst().trophies().isEmpty());
        assertEquals(List.of(new Path("FOREIGN_LEAGUE:2", "Bundesliga", 1, null),
                new Path("CHAMPIONS_LEAGUE", "Ligue des champions", null, Finish.WINNER)), view.clubPaths().get(champion));
        assertEquals(List.of(new Path("PILOT_LEAGUE", "Ligue 1", 3, null),
                new Path("NATIONAL_CUP", "Coupe nationale", null, Finish.WINNER),
                new Path("CHAMPIONS_LEAGUE", "Ligue des champions", null, Finish.FINALIST)), view.clubPaths().get(finalist));
        assertEquals(List.of(new Path("PILOT_LEAGUE", "Ligue 1", 2, null),
                new Path("NATIONAL_CUP", "Coupe nationale", null, Finish.QUARTER_FINAL),
                new Path("CHAMPIONS_LEAGUE", "Ligue des champions", null, Finish.LEAGUE_PHASE)), view.clubPaths().get(24L));
        verify(foreign).findCompleteScoreStandings(CLUB, SEASON, 2);
    }

    @Test
    void doesNotInventPathsForASeasonWithoutDetailedData() {
        var historical = new BallonOrSnapshotRepository.View("HISTORICAL", null,
                new BallonOrSnapshotRepository.HistoricalWinner(1, 10, "Joueur", "Club", "BU", 70, 25, 12, 0));
        assertSame(historical.historicalWinner(), paths.read(CLUB, SEASON, historical).historicalWinner());
        assertTrue(paths.read(CLUB, SEASON, historical).clubPaths().isEmpty());
        verifyNoInteractions(calendar, reports, foreign, european);
    }

    private static CareerLeagueStanding standing(int rank, long team) {
        return new CareerLeagueStanding(rank, team, "Club " + team, false, 6, 2, 2, 2, 6, 6, 0, 8, null);
    }

    private static BallonOrSnapshotRepository.View award(long... teams) {
        var places = IntStream.range(0, teams.length).mapToObj(i ->
                new BallonOrSnapshotRepository.Place(i + 1, teams[i], 10, "Joueur", "Club", "BU",
                        "ATTACK", null, 25, 2000, 12, 0, 0, 0, null,
                        List.of(), new BallonOrSnapshotRepository.Scores(35, 10, 10, 0, 55), List.of())).toList();
        return new BallonOrSnapshotRepository.View("AVAILABLE",
                new BallonOrSnapshotRepository.Snapshot(1, "INTERNATIONAL", "A2-G0.627", places), null);
    }
}
