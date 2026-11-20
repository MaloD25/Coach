package com.malo.coach.calendar;

import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.club.ClubService;
import com.malo.coach.club.SquadPlayerResponse;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LiveMatchSetupServiceTest {

    private static final String OWNER = "coach@example.test";
    private static final long MATCH_ID = 42L;

    private final CareerSeasonService seasons = mock(CareerSeasonService.class);
    private final ClubService clubs = mock(ClubService.class);
    private final LiveMatchSetupService setup = new LiveMatchSetupService(seasons, clubs);

    @Test
    void preparesALeagueMatchWithTheRealSquadAtHome() {
        var own = ownSquad();
        var fixture = fixture("PILOT_LEAGUE", "Ligue pilote", true);
        when(seasons.findNextMatch(OWNER)).thenReturn(Optional.of(fixture));
        when(clubs.getMySquad(OWNER)).thenReturn(Optional.of(own));

        var ready = setup.prepare(OWNER, MATCH_ID);

        assertEquals(fixture, ready.fixture());
        assertEquals(own, ready.homeSquad());
        assertEquals(11, ready.state().home().starters().size());
        assertEquals(List.of(12L, 13L), ready.state().home().bench().stream()
                .map(LiveMatchEngine.Player::id).toList());
        assertEquals(22, ready.awaySquad().size());
        assertTrue(ready.awaySquad().stream().noneMatch(bot -> own.stream()
                .anyMatch(player -> player.id().equals(bot.id()))));
        assertEquals(0, ready.state().minute());
        assertTrue(ready.state().events().isEmpty());
    }

    @Test
    void putsTheRealSquadOnTheAwaySideForACupFixture() {
        var own = ownSquad();
        var fixture = fixture("NATIONAL_CUP", "Coupe nationale", false);
        when(seasons.findNextMatch(OWNER)).thenReturn(Optional.of(fixture));
        when(clubs.getMySquad(OWNER)).thenReturn(Optional.of(own));

        var ready = setup.prepare(OWNER, MATCH_ID);

        assertEquals(fixture, ready.fixture());
        assertEquals(own, ready.awaySquad());
        assertEquals(11L, ready.state().away().starters().getLast().id());
        assertEquals(11, ready.state().home().starters().size());
        assertEquals(ready.homeSquad(), setup.prepare(OWNER, MATCH_ID).homeSquad());
    }

    @Test
    void refusesARequestForAMatchThatIsNotNext() {
        when(seasons.findNextMatch(OWNER))
                .thenReturn(Optional.of(fixture("PILOT_LEAGUE", "Ligue pilote", true)));

        assertThrows(CareerMatchSimulationService.MatchNotPlayableException.class,
                () -> setup.prepare(OWNER, MATCH_ID + 1));
        verifyNoInteractions(clubs);
    }

    @Test
    void fillsAMissingPositionFromTheBenchAndKeepsTheNaturalStarters() {
        var own = ownSquad().stream()
                .filter(player -> !player.position().equals("DD"))
                .toList();
        when(seasons.findNextMatch(OWNER))
                .thenReturn(Optional.of(fixture("PILOT_LEAGUE", "Ligue pilote", true)));
        when(clubs.getMySquad(OWNER)).thenReturn(Optional.of(own));

        var lineup = setup.prepare(OWNER, MATCH_ID).state().home();

        assertEquals(11, lineup.starters().size());
        assertEquals(13L, lineup.starters().get(9).id());
        assertEquals(11L, lineup.starters().getLast().id());
        assertEquals(List.of(12L), lineup.bench().stream()
                .map(LiveMatchEngine.Player::id).toList());
    }

    private static CareerMatch fixture(String code, String name, boolean playerAtHome) {
        return new CareerMatch(MATCH_ID, code, name, 1, LocalDate.of(2026, 9, 9),
                playerAtHome ? "Mon Club" : "Union Nord",
                playerAtHome ? "Union Nord" : "Mon Club",
                playerAtHome, null, null, null, null);
    }

    private static List<SquadPlayerResponse> ownSquad() {
        return List.of(
                player(1, "AG"), player(2, "BU"), player(3, "AD"),
                player(4, "MC"), player(5, "MDC"), player(6, "MOC"),
                player(7, "DG"), player(8, "DC"), player(9, "DC"), player(10, "DD"),
                player(11, "G"), player(12, "G"), player(13, "DC"));
    }

    private static SquadPlayerResponse player(long id, String position) {
        return new SquadPlayerResponse(id, "Joueur " + id, position, (short) 80, CardTier.TITULAIRE);
    }
}