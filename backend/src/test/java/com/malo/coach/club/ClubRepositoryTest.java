
package com.malo.coach.club;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import com.malo.coach.catalog.organization.League;
import com.malo.coach.catalog.organization.RealClub;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.util.List;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.malo.coach.catalog.player.Player;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import({ ClubService.class, ClubLineupRepository.class })
class ClubRepositoryTest {

        @Container
        static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

        @DynamicPropertySource
        static void configureDatabase(DynamicPropertyRegistry registry) {
                registry.add("spring.datasource.url", postgres::getJdbcUrl);
                registry.add("spring.datasource.username", postgres::getUsername);
                registry.add("spring.datasource.password", postgres::getPassword);
        }

        @Autowired
        private ClubRepository clubRepository;

        @Autowired
        private UserRepository userRepository;

        @Autowired
        private EntityManager entityManager;

        @Autowired
        private JdbcTemplate jdbc;

        @Autowired
        private ClubLineupRepository lineupRepository;

        @Autowired
        private PlatformTransactionManager transactionManager;

        @Test
        void shouldSaveClubAndFindItByOwner() {

                User owner = userRepository.saveAndFlush(
                                new User("ManagerTest", "manager@test.fr", "hashedPassword"));

                Club club = new Club(
                                owner,
                                "Coach FC",
                                "Coach Arena",
                                "Montpellier",
                                "France");

                clubRepository.saveAndFlush(club);

                entityManager.clear();

                Club savedClub = clubRepository
                                .findByOwner_Id(owner.getId())
                                .orElseThrow();

                assertEquals("Coach FC", savedClub.getName());
                assertEquals("Coach Arena", savedClub.getStadiumName());
                assertEquals(owner.getId(), savedClub.getOwner().getId());

                assertTrue(clubRepository.existsByOwner_Id(owner.getId()));
        }

        @Test
        void shouldRejectTwoClubsForSameUser() {

                User owner = userRepository.saveAndFlush(
                                new User("ManagerTest2", "manager2@test.fr", "hashedPassword"));

                Club firstClub = new Club(
                                owner, "Coach FC", "Arena 1", "Montpellier", "France");

                clubRepository.saveAndFlush(firstClub);

                Club secondClub = new Club(
                                owner, "Second FC", "Arena 2", "Lyon", "France");

                assertThrows(
                                DataIntegrityViolationException.class,
                                () -> clubRepository.saveAndFlush(secondClub));
        }

        @Test
        void shouldPersistClubCustomization() {

                User owner = userRepository.saveAndFlush(
                                new User(
                                                "CustomManager",
                                                "custom@test.fr",
                                                "hashedPassword"));

                Club club = new Club(
                                owner,
                                "FC Riviere",
                                "Stade de la Riviere",
                                "Montpellier",
                                "France");

                club.customize(
                                "Les Riverains",
                                "lion",
                                "classique",
                                "#006341",
                                "#F6F0DC",
                                "#F4BB36");

                clubRepository.saveAndFlush(club);

                // Vider le cache JPA pour relire les données en base.
                entityManager.clear();

                Club savedClub = clubRepository
                                .findByOwner_Id(owner.getId())
                                .orElseThrow();

                assertEquals("Les Riverains", savedClub.getSupportersName());
                assertEquals("lion", savedClub.getLogoId());
                assertEquals("classique", savedClub.getHomeKitId());

                assertEquals("#006341", savedClub.getPrimaryColor());
                assertEquals("#F6F0DC", savedClub.getSecondaryColor());
                assertEquals("#F4BB36", savedClub.getDetailColor());
        }

        @Test
        void shouldPersistAndReloadSquadPlayers() {
                User owner = userRepository.saveAndFlush(
                                new User("SquadManager", "squad@test.fr", "hashedPassword"));

                Player goalkeeper = new Player("Gardien test", "G", (short) 75);
                Player striker = new Player("Attaquant test", "BU", (short) 80);
                entityManager.persist(goalkeeper);
                entityManager.persist(striker);

                Club club = new Club(owner, "Coach FC", "Coach Arena", "Montpellier", "France");
                club.addSquadPlayer(goalkeeper);
                club.addSquadPlayer(striker);
                clubRepository.saveAndFlush(club);

                entityManager.clear();

                Club reloaded = clubRepository.findByOwner_Id(owner.getId()).orElseThrow();
                Set<Long> playerIds = reloaded.getSquadPlayers().stream()
                                .map(Player::getId)
                                .collect(Collectors.toSet());

                assertEquals(Set.of(goalkeeper.getId(), striker.getId()), playerIds);
        }

        @Autowired
        private ClubService clubService;

        @Test
        void shouldCreateClubAndReloadItsStarterSquad() {
                String email = "starter-integration@test.fr";
                userRepository.saveAndFlush(
                                new User("StarterManager", email, "hashedPassword"));

                League league = new League(
                                "Ligue test effectif", "France", (short) 1,
                                "test", "starter-integration-d1");
                entityManager.persist(league);

                RealClub realClub = new RealClub(
                                "Club réel test", league, "test", "starter-integration-club");
                entityManager.persist(realClub);

                for (String position : List.of(
                                "G", "DG", "DC", "DD", "MDC", "MC", "MOC", "AG", "BU", "AD")) {
                        for (int i = 0; i < 5; i++) {
                                Player player = new Player(
                                                "Joueur " + position + " " + i, position, (short) 75);
                                player.assignRealClub(realClub);
                                entityManager.persist(player);
                        }
                }
                entityManager.flush();

                CreateClubRequest request = new CreateClubRequest(
                                "Coach FC", "Coach Arena", "Montpellier", "France",
                                "Les Coachois", "lion", "classique",
                                "#006341", "#F6F0DC", "#F4BB36");

                Club created = clubService.createClub(email, request);
                Set<Long> drawnIds = created.getSquadPlayers().stream()
                                .map(Player::getId)
                                .collect(Collectors.toSet());

                assertEquals(22, drawnIds.size());

                entityManager.flush();
                entityManager.clear();

                Club reloaded = clubService.getMyClub(email).orElseThrow();
                Set<Long> reloadedIds = reloaded.getSquadPlayers().stream()
                                .map(Player::getId)
                                .collect(Collectors.toSet());

                assertEquals(created.getId(), reloaded.getId());
                assertEquals(drawnIds, reloadedIds);
                entityManager.clear();

                var squad = clubService.getMySquad(email).orElseThrow();
                Set<Long> responseIds = squad.stream()
                                .map(SquadPlayerResponse::id)
                                .collect(Collectors.toSet());

                assertEquals(22, squad.size());
                assertEquals(drawnIds, responseIds);
        }

        @Test
        void shouldReadAndReplaceClubLineupSlotsInOrder() {
                // Créer un utilisateur et deux joueurs
                User owner = userRepository.saveAndFlush(
                                new User("LineupManager", "lineup@test.fr", "hashedPassword"));

                Player goalkeeper = new Player("Gardien test", "G", (short) 75);
                Player striker = new Player("Attaquant test", "BU", (short) 80);

                entityManager.persist(goalkeeper);
                entityManager.persist(striker);

                // Créer un club possédant ces deux joueurs
                Club club = new Club(
                                owner, "Coach FC", "Coach Arena", "Montpellier", "France");

                club.addSquadPlayer(goalkeeper);
                club.addSquadPlayer(striker);
                clubRepository.saveAndFlush(club);

                // Enregistrer deux emplacements volontairement dans le désordre
                jdbc.update("""
                                INSERT INTO club_lineup_slots (club_id, slot_index, player_id)
                                VALUES (?, ?, ?), (?, ?, ?)
                                """,
                                club.getId(), 10, goalkeeper.getId(),
                                club.getId(), 1, striker.getId());

                // Vérifier que le repository renvoie les emplacements dans l'ordre
                var lineup = lineupRepository.findByClubId(club.getId());

                assertEquals(List.of(
                                new ClubLineupRepository.LineupSlot(1, striker.getId()),
                                new ClubLineupRepository.LineupSlot(10, goalkeeper.getId())), lineup);

                // Remplacer l'ancienne composition
                lineupRepository.replaceClubLineup(club.getId(), List.of(
                                new ClubLineupRepository.LineupSlot(0, goalkeeper.getId()),
                                new ClubLineupRepository.LineupSlot(9, striker.getId())));

                // Vérifier que les anciens emplacements ont disparu
                assertEquals(List.of(
                                new ClubLineupRepository.LineupSlot(0, goalkeeper.getId()),
                                new ClubLineupRepository.LineupSlot(9, striker.getId())),
                                lineupRepository.findByClubId(club.getId()));
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void shouldKeepPreviousLineupWhenReplacementFails() {

                // Préparer les données dans une transaction validée.
                long[] ids = new TransactionTemplate(transactionManager)
                                .execute(status -> {

                                        User owner = userRepository.saveAndFlush(
                                                        new User("RollbackManager",
                                                                        "lineup-rollback@test.fr",
                                                                        "hashedPassword"));

                                        Player goalkeeper = new Player("Gardien test", "G", (short) 75);

                                        Player striker = new Player("Attaquant test", "BU", (short) 80);

                                        entityManager.persist(goalkeeper);
                                        entityManager.persist(striker);

                                        Club club = new Club(
                                                        owner, "Coach FC", "Coach Arena",
                                                        "Montpellier", "France");

                                        club.addSquadPlayer(goalkeeper);
                                        club.addSquadPlayer(striker);

                                        clubRepository.saveAndFlush(club);
                                        entityManager.flush();

                                        jdbc.update("""
                                                        INSERT INTO club_lineup_slots
                                                            (club_id, slot_index, player_id)
                                                        VALUES (?, ?, ?), (?, ?, ?)
                                                        """,
                                                        club.getId(), 1, striker.getId(),
                                                        club.getId(), 10, goalkeeper.getId());

                                        return new long[] {
                                                        club.getId(),
                                                        striker.getId()
                                        };
                                });

                assertNotNull(ids);

                long clubId = ids[0];
                long strikerId = ids[1];

                // Conserver la composition initiale.
                var original = lineupRepository.findByClubId(clubId);

                assertEquals(2, original.size());

                // Tenter d'enregistrer deux fois le même joueur.
                var invalid = List.of(
                                new ClubLineupRepository.LineupSlot(1, strikerId),
                                new ClubLineupRepository.LineupSlot(10, strikerId));

                assertThrows(DataIntegrityViolationException.class,
                                () -> lineupRepository.replaceClubLineup(
                                                clubId, invalid));

                // L'ancienne composition doit être intacte.
                assertEquals(original,
                                lineupRepository.findByClubId(clubId));
        }

}
