
package com.malo.coach.player;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlayerCatalogImportServiceTest {

    private PlayerRepository repository;
    private PlayerCatalogImportService service;

    private static final String HEADER =
            "source\tsource_player_id\tname\tposition\toverall_rating\n";

    @BeforeEach
    void setUp() {
        repository = mock(PlayerRepository.class);
        service = new PlayerCatalogImportService(repository);
    }

    private PlayerCatalogImportService.ImportResult importText(
            String data) {

        return service.importRows(
                new ByteArrayInputStream(
                        data.getBytes(StandardCharsets.UTF_8)
                )
        );
    }

    @Test
    void shouldImportTwoPlayers() {
        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tG\t80\n"
                + "wikidata\tQ101\tJoueur B\tBU\t90\n";

        when(repository.findBySourceAndSourcePlayerId(
                anyString(), anyString()
        )).thenReturn(Optional.empty());

        var result = importText(data);

        assertEquals(2, result.imported());
        assertEquals(0, result.alreadyPresent());
        verify(repository, times(2)).save(any(Player.class));
    }

    @Test
    void shouldSkipExistingPlayer() {
        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tG\t80\n";

        when(repository.findBySourceAndSourcePlayerId(
                "wikidata", "Q100"
        )).thenReturn(Optional.of(
                new Player("Joueur A", "G", (short) 80)
        ));

        var result = importText(data);

        assertEquals(0, result.imported());
        assertEquals(1, result.alreadyPresent());
        verify(repository, never()).save(any());
    }

    @Test
    void shouldRejectInvalidPosition() {
        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tXYZ\t80\n";

        assertThrows(
                IllegalArgumentException.class,
                () -> importText(data)
        );

        verify(repository, never()).save(any());
    }

    @Test
    void shouldRejectDuplicateIdentifierInFile() {
        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tG\t80\n"
                + "wikidata\tQ100\tJoueur B\tBU\t85\n";

        assertThrows(
                IllegalArgumentException.class,
                () -> importText(data)
        );
    }

    @Test
    void shouldRejectInvalidRating() {
        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tG\t105\n";

        assertThrows(
                IllegalArgumentException.class,
                () -> importText(data)
        );

        verify(repository, never()).save(any());
    }
}
