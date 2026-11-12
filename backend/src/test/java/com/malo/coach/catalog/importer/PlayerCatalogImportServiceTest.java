
package com.malo.coach.catalog.importer;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.malo.coach.catalog.importer.PlayerCatalogImportService;
import com.malo.coach.catalog.player.Player;
import com.malo.coach.catalog.player.PlayerRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class PlayerCatalogImportServiceTest {

    private PlayerRepository repository;
    private PlayerCatalogImportService service;

    private static final String HEADER = "source\tsource_player_id\tname\tposition\t"
            + "overall_rating\tnationality\tsecondary_positions\n";

    @BeforeEach
    void setUp() {
        repository = mock(PlayerRepository.class);
        service = new PlayerCatalogImportService(repository);
    }

    private PlayerCatalogImportService.ImportResult importText(String data) {
        return service.importRows(
                new ByteArrayInputStream(
                        data.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void shouldImportTwoPlayers() {
        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tG\t80\tFrance\t\n"
                + "wikidata\tQ101\tJoueur B\tBU\t90\tNorvege\tAG\n";

        when(repository.findBySourceAndSourcePlayerId(
                anyString(), anyString())).thenReturn(Optional.empty());

        var result = importText(data);

        assertEquals(2, result.imported());
        assertEquals(0, result.updated());

        verify(repository, times(2)).save(any(Player.class));
    }

    @Test
    void shouldUpdateExistingPlayer() {
        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tBU\t85\tFrance\tAG\n";

        Player existing = new Player(
                "Ancien nom",
                "DC",
                (short) 70,
                "wikidata",
                "Q100");

        when(repository.findBySourceAndSourcePlayerId(
                "wikidata", "Q100")).thenReturn(Optional.of(existing));

        var result = importText(data);

        assertEquals(0, result.imported());
        assertEquals(1, result.updated());

        assertEquals("Joueur A", existing.getName());
        assertEquals("BU", existing.getPosition());
        assertEquals(85, existing.getOverallRating());
        assertEquals("France", existing.getNationality());
        assertTrue(
                existing.getSecondaryPositions().contains("AG"));

        verify(repository).save(existing);
    }

    @Test
    void shouldRejectInvalidPosition() {
        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tXYZ\t80\tFrance\t\n";

        assertThrows(
                IllegalArgumentException.class,
                () -> importText(data));

        verify(repository, never()).save(any());
    }

    @Test
    void shouldRejectDuplicateIdentifierInFile() {
        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tG\t80\tFrance\t\n"
                + "wikidata\tQ100\tJoueur B\tBU\t85\tFrance\t\n";

        assertThrows(
                IllegalArgumentException.class,
                () -> importText(data));
    }

    @Test
    void shouldRejectInvalidRating() {
        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tG\t105\tFrance\t\n";

        assertThrows(
                IllegalArgumentException.class,
                () -> importText(data));

        verify(repository, never()).save(any());
    }

    @Test
    void shouldRejectInvalidSecondaryPosition() {
        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tBU\t85\tFrance\tXYZ\n";

        assertThrows(
                IllegalArgumentException.class,
                () -> importText(data));

        verify(repository, never()).save(any());
    }

    @Test
    void shouldRejectMainPositionAsSecondary() {
        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tBU\t85\tFrance\tBU\n";

        assertThrows(
                IllegalArgumentException.class,
                () -> importText(data));

        verify(repository, never()).save(any());
    }
}
