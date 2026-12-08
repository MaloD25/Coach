package com.malo.coach.calendar;

import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class SportingSeasonProgressServiceTest {
    private static final String EMAIL = "progression@example.test";
    private static final long CLUB = 5L;
    private static final long SEASON = 11L;
    private static final LocalDate DATE = LocalDate.of(2026, 9, 9);

    private final ClubRepository clubs = mock(ClubRepository.class);
    private final CareerCalendarRepository calendar = mock(CareerCalendarRepository.class);
    private final SportingRoundRepository rounds = mock(SportingRoundRepository.class);
    private final NationalCupRoundService cup = mock(NationalCupRoundService.class);
    private final ChampionsLeaguePlayService european = mock(ChampionsLeaguePlayService.class);
    private final SportingSeasonProgressService service =
            new SportingSeasonProgressService(clubs, calendar, rounds, cup, european);

    @BeforeEach
    void currentFullSeason() {
        var club = mock(Club.class);
        when(club.getId()).thenReturn(CLUB);
        when(clubs.findByOwnerEmailForUpdate(EMAIL)).thenReturn(Optional.of(club));
        when(calendar.findLatestSeason(CLUB)).thenReturn(Optional.of(new CareerCalendarRepository.SeasonIdentity(
                SEASON, LocalDate.of(2026, 8, 15), SportingSeasonFormat.FULL_18)));
    }

    @Test
    void settlesOnlyOneNeutralRoundPerCommand() {
        when(rounds.next(SEASON)).thenReturn(Optional.of(
                new SportingRoundRepository.Round(32, "NATIONAL_CUP", 1, DATE, null, 2, true, true)));
        assertEquals(new SportingSeasonProgressService.Progress(
                SportingSeasonProgressService.State.NEUTRAL_ROUND_PLAYED, DATE, null), service.advance(EMAIL, SEASON));
        verify(rounds).next(SEASON);
        verify(cup).playRound(EMAIL, 32, 1);
        verifyNoMoreInteractions(cup);
        verifyNoInteractions(european);
    }

    @Test
    void stopsAtThePlayerMatchAndRejectsAnotherMatch() {
        when(rounds.next(SEASON)).thenReturn(Optional.of(
                new SportingRoundRepository.Round(32, "NATIONAL_CUP", 1, DATE, 9L, 2, true, true)));
        assertEquals(new SportingSeasonProgressService.Progress(
                SportingSeasonProgressService.State.PLAYER_MATCH_READY, DATE, 9L), service.advance(EMAIL, SEASON));
        assertThrows(CareerMatchSimulationService.MatchNotPlayableException.class,
                () -> service.requirePlayerMatch(CLUB, SEASON, 10));
        verifyNoInteractions(cup, european);
    }

    @Test
    void refusesAnUnmaterializedReservation() {
        when(rounds.next(SEASON)).thenReturn(Optional.of(
                new SportingRoundRepository.Round(32, "NATIONAL_CUP", 1, DATE, null, 0, false, false)));
        assertThrows(IllegalStateException.class, () -> service.advance(EMAIL, SEASON));
        verifyNoInteractions(cup, european);
    }

    @Test
    void requiresSportingCompletionEvenWithoutPendingFixtures() {
        when(rounds.next(SEASON)).thenReturn(Optional.empty());
        assertThrows(IllegalStateException.class, () -> service.advance(EMAIL, SEASON));
        when(calendar.isSeasonCompleted(SEASON)).thenReturn(true);
        assertEquals(SportingSeasonProgressService.State.FINISHED, service.advance(EMAIL, SEASON).state());
    }

    @Test
    void refusesAnOldOrOtherSeasonBeforeReadingItsCalendar() {
        assertThrows(IllegalArgumentException.class, () -> service.advance(EMAIL, SEASON + 1));
        verifyNoInteractions(rounds, cup, european);
    }

    @Test
    void advancesBetweenPlayerMatchesAndStopsAtTheNextOne() {
        var fixture = playerMatch();
        when(rounds.next(SEASON)).thenReturn(
                Optional.of(new SportingRoundRepository.Round(32, "NATIONAL_CUP", 1, DATE, null, 2, true, true)),
                Optional.of(new SportingRoundRepository.Round(31, "PILOT_LEAGUE", 4, DATE, 9L, 9, true, true)));
        when(calendar.findFirstPlayerMatch(SEASON)).thenReturn(Optional.of(fixture));
        when(calendar.findCompletedPlayerMatch(CLUB, SEASON, 8)).thenReturn(Optional.of(fixture));
        when(calendar.isLatestCompletedPlayerMatch(CLUB, DATE, 8)).thenReturn(true);

        assertTrue(service.advanceAfterMatch(EMAIL, 8));
        assertFalse(service.advanceAfterMatch(EMAIL, 8));
        verify(cup).playRound(EMAIL, 32, 1);
        verifyNoMoreInteractions(cup);
        verifyNoInteractions(european);
    }

    @Test
    void leavesClosingRoundsToTheExplicitCommandAndIgnoresAReplayFromAnOlderMatch() {
        when(rounds.next(SEASON)).thenReturn(Optional.of(
                new SportingRoundRepository.Round(32, "NATIONAL_CUP", 1, DATE, null, 2, true, true)));
        assertFalse(service.advanceAfterMatch(EMAIL, 8));

        var fixture = playerMatch();
        when(calendar.findFirstPlayerMatch(SEASON)).thenReturn(Optional.of(fixture));
        when(calendar.findCompletedPlayerMatch(CLUB, SEASON, 8)).thenReturn(Optional.of(fixture));
        when(calendar.isLatestCompletedPlayerMatch(CLUB, DATE, 8)).thenReturn(false);
        assertFalse(service.advanceAfterMatch(EMAIL, 8));
        verifyNoInteractions(cup, european);
    }

    private static CareerMatch playerMatch() {
        return new CareerMatch(8, "PILOT_LEAGUE", "Championnat", 4, DATE, "Local", "Visiteur", true,
                1, 0, null, null);
    }
}
