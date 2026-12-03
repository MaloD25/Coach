
package com.malo.coach.catalog.importer;

import com.malo.coach.catalog.organization.RealClub;
import com.malo.coach.catalog.organization.RealClubRepository;
import com.malo.coach.catalog.player.Player;
import com.malo.coach.catalog.player.PlayerRepository;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class PlayerCatalogImportServiceTest {

    private PlayerRepository repository;
    private RealClubRepository realClubRepository;
    private PlayerCatalogImportService service;

    private RealClub realClub;

    private static final String HEADER =
            "source\tsource_player_id\tname\tposition\t"
            + "overall_rating\tnationality\tsecondary_positions\t"
            + "club_source\tclub_source_id\n";

    @BeforeEach
    void setUp() {
        repository = mock(PlayerRepository.class);
        realClubRepository = mock(RealClubRepository.class);
        realClub = mock(RealClub.class);

        service = new PlayerCatalogImportService(
                repository,
                realClubRepository
        );
    }

    private PlayerCatalogImportService.ImportResult importText(
            String data) {

        return service.importRows(
                new ByteArrayInputStream(
                        data.getBytes(StandardCharsets.UTF_8)
                )
        );
    }

    private void mockExistingClub() {
        when(realClubRepository.findBySourceAndSourceClubId(
                "wikidata",
                "Q8682"
        )).thenReturn(Optional.of(realClub));
    }

    @Test
    void acceptsWideMidfieldersAndRejectsLegacyCodes() {
        mockExistingClub();
        when(repository.findBySourceAndSourcePlayerId(anyString(), anyString())).thenReturn(Optional.empty());
        String prefix = "wikidata\tQ101\tJoueur\t";
        String suffix = "\t80\tFrance\t\twikidata\tQ8682\n";
        for (String position : new String[] {"MG", "MD"}) {
            assertEquals(1, importText(HEADER + prefix + position + suffix).imported());
        }
        for (String position : new String[] {"DGL", "DDL"}) {
            assertThrows(IllegalArgumentException.class, () -> importText(HEADER + prefix + position + suffix));
        }
    }

    @Test
    void shouldImportTwoPlayers() {

        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tG\t80\tFrance\t\twikidata\tQ8682\n"
                + "wikidata\tQ101\tJoueur B\tBU\t90\tNorvege\tAG\twikidata\tQ8682\n";

        mockExistingClub();

        when(repository.findBySourceAndSourcePlayerId(
                anyString(),
                anyString()
        )).thenReturn(Optional.empty());

        var result = importText(data);

        assertEquals(2, result.imported());
        assertEquals(0, result.updated());

        verify(repository, times(2))
                .save(any(Player.class));
    }

    @Test
    void shouldUpdateExistingPlayer() {

        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tBU\t85\tFrance\tAG\twikidata\tQ8682\n";

        Player existing = new Player(
                "Ancien nom",
                "DC",
                (short) 70,
                "wikidata",
                "Q100"
        );

        RealClub oldClub = mock(RealClub.class);
        existing.assignRealClub(oldClub);

        mockExistingClub();

        when(repository.findBySourceAndSourcePlayerId(
                "wikidata",
                "Q100"
        )).thenReturn(Optional.of(existing));

        var result = importText(data);

        assertEquals(0, result.imported());
        assertEquals(1, result.updated());

        assertEquals("Joueur A", existing.getName());
        assertEquals("BU", existing.getPosition());
        assertEquals(85, existing.getOverallRating());
        assertEquals("France", existing.getNationality());

        assertTrue(
                existing.getSecondaryPositions().contains("AG")
        );

        // Vérifie que l'ancien club a été remplacé.
        assertSame(realClub, existing.getRealClub());

        verify(repository).save(existing);
    }

    @Test
    void shouldRejectInvalidPosition() {

        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tXYZ\t80\tFrance\t\twikidata\tQ8682\n";

        assertThrows(
                IllegalArgumentException.class,
                () -> importText(data)
        );

        verify(repository, never()).save(any());
    }

    @Test
    void shouldRejectDuplicateIdentifierInFile() {

        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tG\t80\tFrance\t\twikidata\tQ8682\n"
                + "wikidata\tQ100\tJoueur B\tBU\t85\tFrance\t\twikidata\tQ8682\n";

        mockExistingClub();

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> importText(data)
        );

        assertTrue(
                exception.getMessage().contains("Identifiant répété")
        );
    }

    @Test
    void shouldRejectInvalidRating() {

        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tG\t105\tFrance\t\twikidata\tQ8682\n";

        assertThrows(
                IllegalArgumentException.class,
                () -> importText(data)
        );

        verify(repository, never()).save(any());
    }

    @Test
    void shouldRejectInvalidSecondaryPosition() {

        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tBU\t85\tFrance\tXYZ\twikidata\tQ8682\n";

        assertThrows(
                IllegalArgumentException.class,
                () -> importText(data)
        );

        verify(repository, never()).save(any());
    }

    @Test
    void shouldRejectMainPositionAsSecondary() {

        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tBU\t85\tFrance\tBU\twikidata\tQ8682\n";

        assertThrows(
                IllegalArgumentException.class,
                () -> importText(data)
        );

        verify(repository, never()).save(any());
    }

    @Test
    void shouldRejectUnknownRealClub() {

        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tBU\t85\tFrance\tAG\twikidata\tUNKNOWN\n";

        when(realClubRepository.findBySourceAndSourceClubId(
                "wikidata",
                "UNKNOWN"
        )).thenReturn(Optional.empty());

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> importText(data)
        );

        assertTrue(
                exception.getMessage().contains("Club réel introuvable")
        );

        verify(repository, never()).save(any());
    }

    @Test
    void shouldRejectMissingClubIdentifier() {

        String data = HEADER
                + "wikidata\tQ100\tJoueur A\tBU\t85\tFrance\tAG\twikidata\t\n";

        assertThrows(
                IllegalArgumentException.class,
                () -> importText(data)
        );

        verifyNoInteractions(realClubRepository);
        verify(repository, never()).save(any());
    }
}
