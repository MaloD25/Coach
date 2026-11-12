package com.malo.coach.catalog.player;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.catalog.player.Player;
import com.malo.coach.catalog.player.PlayerRepository;
import com.malo.coach.catalog.player.PlayerResponse;
import com.malo.coach.catalog.player.PlayerService;

import java.util.List;
import java.util.Optional;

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

        when(playerRepository.findById(1L))
                .thenReturn(Optional.of(player));

        PlayerResponse result = playerService.getPlayerById(1L);

        assertEquals("Haaland", result.name());
        assertEquals(91, result.overallRating());
        assertEquals(CardTier.STAR, result.cardTier());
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