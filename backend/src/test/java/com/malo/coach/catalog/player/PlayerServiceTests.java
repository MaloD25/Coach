package com.malo.coach.catalog.player;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.malo.coach.catalog.organization.League;
import com.malo.coach.catalog.organization.RealClub;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlayerServiceTests {

    private PlayerRepository playerRepository;
    private PlayerService playerService;

    @BeforeEach
    void setUp() {
        playerRepository = mock(PlayerRepository.class);
        playerService = new PlayerService(playerRepository);
    }

    @Test
    void shouldReturnAllPlayers() {

        Player player = new Player("Mbappe", "BU", (short) 92);

        when(playerRepository.findAll())
                .thenReturn(List.of(player));

        List<PlayerResponse> result = playerService.getAllPlayers();

        assertEquals(1, result.size());
        assertEquals("Mbappe", result.get(0).name());
        assertEquals(CardTier.GOAT, result.get(0).cardTier());
    }

    @Test
    void shouldReturnPlayerById() {

        Player player = new Player("Haaland", "BU", (short) 91);
        player.updateFromCatalog("Haaland", "BU", (short) 91, "Norvège", Set.of());
        var league = new League("Premier League", "Angleterre", (short) 1, "api-football", "39");
        player.assignRealClub(new RealClub("Manchester City", league, "api-football", "50"));

        when(playerRepository.findById(1L))
                .thenReturn(Optional.of(player));

        PlayerResponse result = playerService.getPlayerById(1L);

        assertEquals("Haaland", result.name());
        assertEquals(91, result.overallRating());
        assertEquals(CardTier.STAR, result.cardTier());
        assertEquals("Norvège", result.nationality());
        assertEquals("Manchester City", result.realClubName());
        assertEquals("Premier League", result.leagueName());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "Inconnue"})
    void shouldReturnAbsentDetailsForHistoricalPlayers(String nationality) {
        Player player = new Player("Gardien de test", "G", (short) 75);
        player.updateFromCatalog("Gardien de test", "G", (short) 75, nationality, Set.of());
        when(playerRepository.findById(1L)).thenReturn(Optional.of(player));

        PlayerResponse result = playerService.getPlayerById(1L);

        assertEquals("Gardien de test", result.name());
        assertEquals("G", result.position());
        assertEquals(CardTier.ROOKIE, result.cardTier());
        assertNull(result.nationality());
        assertNull(result.realClubName());
        assertNull(result.leagueName());
    }

    @Test
    void shouldReturn404WhenPlayerDoesNotExist() {

        when(playerRepository.findById(999L))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> playerService.getPlayerById(999L)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }
}
