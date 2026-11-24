package com.malo.coach.pack;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.catalog.player.Player;
import com.malo.coach.catalog.player.PlayerRepository;
import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;
import jakarta.persistence.EntityManager;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.stream.IntStream;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = "coach.catalog.import.enabled=false")
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class PackAvailabilityIntegrationTest {

        private static final String PACKS_URL = "/api/clubs/me/packs";
        private static final String AVAILABILITY_URL = PACKS_URL + "/availability";

        @Container
        static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

        @DynamicPropertySource
        static void configureDatabase(DynamicPropertyRegistry registry) {
                registry.add("spring.datasource.url", postgres::getJdbcUrl);
                registry.add("spring.datasource.username", postgres::getUsername);
                registry.add("spring.datasource.password", postgres::getPassword);
        }

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private UserRepository users;

        @Autowired
        private ClubRepository clubs;

        @Autowired
        private PackOpeningRepository openings;

        @Autowired
        private PlayerRepository playerRepository;

        @Autowired
        private EntityManager entityManager;

        @Autowired
        private PackOpeningService openingService;

        @Autowired
        private PackAvailabilityService availabilityService;

        @Autowired
        private JdbcTemplate jdbc;

        @Test
        @WithMockUser(username = "first-pack@test.fr")
        void firstPackIsReadyEvenIfAnotherClubOpenedOne() throws Exception {
                createClub("first-pack@test.fr");
                Club otherClub = createClub("other-pack@test.fr");
                openings.saveAndFlush(new PackOpening(otherClub, Instant.now(), 1L));

                entityManager.clear();

                mockMvc.perform(get(AVAILABILITY_URL))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.available").value(true))
                                .andExpect(jsonPath("$.nextAvailableAt").doesNotExist())
                                .andExpect(jsonPath("$.packNumber").value(1));
        }

        @Test
        @WithMockUser(username = "cooldown@test.fr")
        void countdownUsesTheMostRecentOpening() throws Exception {
                Club club = createClub("cooldown@test.fr");
                Instant latest = Instant.now().truncatedTo(ChronoUnit.SECONDS).minusSeconds(60);

                openings.saveAndFlush(new PackOpening(club, latest, 2L));
                openings.saveAndFlush(new PackOpening(club, latest.minusSeconds(3600), 1L));

                mockMvc.perform(get(AVAILABILITY_URL))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.available").value(false))
                                .andExpect(jsonPath("$.nextAvailableAt").value(latest.plusSeconds(1200).toString()))
                                .andExpect(jsonPath("$.packNumber").value(3));
        }

        @Test
        @WithMockUser(username = "no-club@test.fr")
        void returns204WhenUserHasNoClub() throws Exception {
                mockMvc.perform(get(AVAILABILITY_URL))
                                .andExpect(status().isNoContent());
        }

        @Test
        void rejectsAnonymousRequests() throws Exception {
                mockMvc.perform(get(AVAILABILITY_URL))
                                .andExpect(status().isForbidden());
        }

        @Test
        void reloadsTheFiveCardsInRevealOrderWithoutChangingTheSquad() {
                Club club = createClub("pack-storage@test.fr");
                Long clubId = club.getId();

                List<Player> players = List.of(
                                new Player("Goat test", "BU", (short) 94),
                                new Player("Star test", "AD", (short) 89),
                                new Player("Titulaire test", "MDC", (short) 83),
                                new Player("Rookie test", "MC", (short) 75),
                                new Player("Tkt test", "DC", (short) 68));

                players.forEach(entityManager::persist);

                // L'ordre de révélation est l'inverse de l'ordre d'insertion des joueurs.
                List<Player> revealOrder = players.reversed();
                List<Long> expectedIds = revealOrder.stream().map(Player::getId).toList();

                openings.saveAndFlush(new PackOpening(club, Instant.now(), 1L, revealOrder));
                entityManager.clear();

                PackOpening reloaded = openings
                                .findFirstByClub_IdOrderByOpenedAtDesc(clubId)
                                .orElseThrow();

                assertEquals(expectedIds, reloaded.getCards().stream().map(Player::getId).toList());

                Number squadSize = (Number) entityManager.createNativeQuery("""
                                SELECT COUNT(*) FROM club_players WHERE club_id = :clubId
                                """)
                                .setParameter("clubId", clubId)
                                .getSingleResult();

                assertEquals(0L, squadSize.longValue());
        }

        @Test
        @WithMockUser(username = "pack-open@test.fr")
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void opensOnceAndReloadsTheSameCardsWithoutRecruiting() throws Exception {
                createClub("pack-open@test.fr");

                playerRepository.saveAllAndFlush(List.of(
                                new Player("Goat ouverture", "BU", (short) 94),
                                new Player("Star ouverture", "AD", (short) 89),
                                new Player("Titulaire ouverture", "MDC", (short) 83),
                                new Player("Rookie ouverture", "MC", (short) 75),
                                new Player("Tkt ouverture", "DC", (short) 68)));

                mockMvc.perform(get(AVAILABILITY_URL))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.available").value(true))
                                .andExpect(jsonPath("$.packNumber").value(1));

                String original = mockMvc.perform(post(PACKS_URL + "/1/open").with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.packNumber").value(1))
                                .andExpect(jsonPath("$.cards.length()").value(5))
                                .andReturn().getResponse().getContentAsString();

                mockMvc.perform(post(PACKS_URL + "/1/open").with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(content().string(original));

                mockMvc.perform(get(PACKS_URL + "/1"))
                                .andExpect(status().isOk())
                                .andExpect(content().string(original));

                mockMvc.perform(post(PACKS_URL + "/2/open").with(csrf()))
                                .andExpect(status().isConflict());

                mockMvc.perform(get("/api/clubs/me/squad"))
                                .andExpect(status().isOk())
                                .andExpect(content().json("[]"));
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void concurrentRequestsConsumeOnlyOnePackFromFullStock() throws Exception {
                String email = "pack-concurrent@test.fr";
                Club club = createClub(email);

                openings.saveAndFlush(new PackOpening(
                                club, Instant.now().minusSeconds(7200), 1L));

                playerRepository.saveAllAndFlush(List.of(
                                new Player("Gardien concurrence", "G", (short) 72),
                                new Player("Défenseur concurrence", "DC", (short) 76),
                                new Player("Milieu concurrence", "MC", (short) 80),
                                new Player("Ailier concurrence", "AD", (short) 86),
                                new Player("Buteur concurrence", "BU", (short) 93)));

                var before = availabilityService.getAvailability(email).orElseThrow();
                assertEquals(3, before.availablePacks());
                assertEquals(2L, before.packNumber());

                var startTogether = new CyclicBarrier(2);
                Callable<PackOpeningService.Result> openSamePack = () -> {
                        startTogether.await(10, TimeUnit.SECONDS);
                        return openingService.open(email, 2L);
                };

                var executor = Executors.newFixedThreadPool(2);
                try {
                        var firstRequest = executor.submit(openSamePack);
                        var secondRequest = executor.submit(openSamePack);

                        var first = firstRequest.get(20, TimeUnit.SECONDS);
                        var second = secondRequest.get(20, TimeUnit.SECONDS);

                        assertEquals(2L, first.packNumber());
                        assertEquals(5, first.cards().size());
                        assertEquals(first, second);

                        var after = availabilityService.getAvailability(email).orElseThrow();
                        assertEquals(2, after.availablePacks());
                        assertEquals(3L, after.packNumber());
                        assertEquals(first.openedAt().plusSeconds(1200), after.nextRefillAt());
                } finally {
                        executor.shutdownNow();
                }
        }

        @Test
        @WithMockUser(username = "pack-confirm@test.fr")
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void confirmsReplacementsOnlyOnceAndPersistsTheSquad() throws Exception {
                Club club = createClub("pack-confirm@test.fr");

                var squad = playerRepository.saveAllAndFlush(
                                IntStream.range(0, 30)
                                                .mapToObj(index -> new Player("Effectif test " + index, "MC",
                                                                (short) 75))
                                                .toList());

                for (Player player : squad) {
                        jdbc.update(
                                        "INSERT INTO club_players (club_id, player_id) VALUES (?, ?)",
                                        club.getId(), player.getId());
                }

                var cards = playerRepository.saveAllAndFlush(
                                IntStream.range(0, 5)
                                                .mapToObj(index -> new Player("Recrue test " + index, "BU", (short) 80))
                                                .toList());

                openings.saveAndFlush(new PackOpening(club, Instant.now(), 1L, cards));

                long recruitId = cards.getFirst().getId();
                long departureId = squad.getFirst().getId();
                String url = "/api/clubs/me/packs/1/confirm";

                String noDeparture = """
                                {"recruitIds":[%d],"departureIds":[]}
                                """.formatted(recruitId);

                mockMvc.perform(post(url).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON).content(noDeparture))
                                .andExpect(status().isConflict());

                String choices = """
                                {"recruitIds":[%d],"departureIds":[%d]}
                                """.formatted(recruitId, departureId);

                String result = mockMvc.perform(post(url).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON).content(choices))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.finalSquadSize").value(30))
                                .andReturn().getResponse().getContentAsString();

                mockMvc.perform(post(url).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON).content(choices))
                                .andExpect(status().isOk())
                                .andExpect(content().json(result));

                mockMvc.perform(post(url).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"recruitIds\":[],\"departureIds\":[]}"))
                                .andExpect(status().isConflict());

                mockMvc.perform(get("/api/clubs/me/packs/1"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.confirmed").value(true));

                var squadAfter = clubs.findSquadPlayerIds(club.getId());
                assertEquals(30, squadAfter.size());
                assertTrue(squadAfter.contains(recruitId));
                assertFalse(squadAfter.contains(departureId));
        }

        @Test
        @WithMockUser(username = "pack-rollback-lineup@test.fr")
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void rollsBackPackWhenLineupCannotBeRepaired() throws Exception {

                String email = "pack-rollback-lineup@test.fr";
                Club club = createClub(email);

                // Préparer 30 joueurs, avec un seul gardien.
                var positions = List.of(
                                "AG", "BU", "AD", "MC", "MDC", "MOC",
                                "DG", "DC", "DC", "DD", "G");

                var squad = playerRepository.saveAllAndFlush(
                                IntStream.range(0, 30)
                                                .mapToObj(index -> new Player(
                                                                "Joueur rollback " + index,
                                                                index < 11 ? positions.get(index) : "DC",
                                                                (short) 75))
                                                .toList());

                for (Player player : squad) {
                        jdbc.update("""
                                        INSERT INTO club_players (club_id, player_id)
                                        VALUES (?, ?)
                                        """, club.getId(), player.getId());
                }

                // Enregistrer un onze complet.
                for (int index = 0; index < 11; index++) {
                        jdbc.update("""
                                        INSERT INTO club_lineup_slots
                                            (club_id, slot_index, player_id)
                                        VALUES (?, ?, ?)
                                        """,
                                        club.getId(),
                                        index,
                                        squad.get(index).getId());
                }

                long goalkeeperId = squad.get(10).getId();

                // Créer cinq cartes de pack, sans nouveau gardien.
                var cards = playerRepository.saveAllAndFlush(
                                IntStream.range(0, 5)
                                                .mapToObj(index -> new Player(
                                                                "Recrue rollback " + index,
                                                                "BU",
                                                                (short) 80))
                                                .toList());

                openings.saveAndFlush(
                                new PackOpening(club, Instant.now(), 1L, cards));

                long recruitId = cards.getFirst().getId();

                // Tenter d'échanger le seul gardien contre un BU.
                String body = """
                                {
                                  "recruitIds": [%d],
                                  "departureIds": [%d]
                                }
                                """.formatted(recruitId, goalkeeperId);

                mockMvc.perform(post("/api/clubs/me/packs/1/confirm")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                                .andExpect(status().isConflict());

                // Vérifier que l'effectif est resté intact.
                var squadAfter = clubs.findSquadPlayerIds(club.getId());

                assertEquals(30, squadAfter.size());
                assertTrue(squadAfter.contains(goalkeeperId));
                assertFalse(squadAfter.contains(recruitId));

                // Vérifier que le onze n'a pas été modifié.
                Long lineupCount = jdbc.queryForObject("""
                                SELECT COUNT(*)
                                FROM club_lineup_slots
                                WHERE club_id = ?
                                """, Long.class, club.getId());

                assertEquals(11L, lineupCount);

                Long savedGoalkeeper = jdbc.queryForObject("""
                                SELECT player_id
                                FROM club_lineup_slots
                                WHERE club_id = ?
                                  AND slot_index = 10
                                """, Long.class, club.getId());

                assertEquals(goalkeeperId, savedGoalkeeper);

                // Le pack doit toujours être en attente de confirmation.
                var opening = openings
                                .findByClub_IdAndPackNumber(club.getId(), 1L)
                                .orElseThrow();

                assertFalse(opening.isConfirmed());
        }

        private Club createClub(String email) {
                User owner = users.saveAndFlush(
                                new User(email.substring(0, email.indexOf('@')), email, "hashedPassword"));

                return clubs.saveAndFlush(
                                new Club(owner, "Coach FC", "Coach Arena", "Montpellier", "France"));
        }

}