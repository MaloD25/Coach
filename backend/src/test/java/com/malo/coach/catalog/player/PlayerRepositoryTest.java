
package com.malo.coach.catalog.player;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.malo.coach.catalog.player.Player;
import com.malo.coach.catalog.player.PlayerRepository;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(
    replace = AutoConfigureTestDatabase.Replace.NONE
)
@Testcontainers
class PlayerRepositoryTest {

    @Container
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private PlayerRepository playerRepository;

    @Test
    void shouldSaveAndFindPlayerByExternalId() {

        Player player = new Player(
                "Joueur Test",
                "BU",
                (short) 84,
                "test-source",
                "TEST-001"
        );

        playerRepository.saveAndFlush(player);

        Player saved = playerRepository
                .findBySourceAndSourcePlayerId(
                        "test-source",
                        "TEST-001"
                )
                .orElseThrow();

        assertEquals("Joueur Test", saved.getName());
        assertEquals(84, saved.getOverallRating());
        assertEquals("TEST-001", saved.getSourcePlayerId());
    }

    @Test
    void shouldRejectDuplicateExternalId() {

        Player first = new Player(
                "Joueur A",
                "BU",
                (short) 80,
                "test-source",
                "TEST-002"
        );

        Player duplicate = new Player(
                "Joueur B",
                "BU",
                (short) 85,
                "test-source",
                "TEST-002"
        );

        playerRepository.saveAndFlush(first);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> playerRepository.saveAndFlush(duplicate)
        );
    }

    @Test
    void shouldKeepLegacyPlayersWithoutExternalId() {

        Player player = new Player(
                "Ancien joueur",
                "G",
                (short) 65
        );

        Player saved = playerRepository.saveAndFlush(player);

        assertNull(saved.getSource());
        assertNull(saved.getSourcePlayerId());
    }
}
