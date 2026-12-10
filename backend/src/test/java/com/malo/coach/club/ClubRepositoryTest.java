
package com.malo.coach.club;

import com.malo.coach.support.IsolatedPostgres;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import com.malo.coach.catalog.organization.League;
import com.malo.coach.catalog.organization.RealClub;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.malo.coach.catalog.player.Player;
import com.malo.coach.news.ClubNewsRepository;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@IsolatedPostgres
@Import({
                ClubService.class,
                ClubNewsRepository.class,
                ClubLineupRepository.class,
                ClubMatchConfigurationService.class
})
class ClubRepositoryTest {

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

        @Autowired
        private ClubMatchConfigurationService configurations;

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
                assertNull(savedClub.getLogoPalette());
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

        @Autowired
        private ClubNewsRepository news;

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
                                "Les Coachois", "dragon", "diagonale",
                                "#006341", "#F6F0DC", "#F4BB36", null,
                                new LogoPalette("#aaa111", "#bbb222", "#ccc333"));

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
                assertEquals("diagonale", reloaded.getHomeKitId());
                assertEquals(Set.of("diagonale"), reloaded.getKits().keySet());
                assertEquals("#006341", reloaded.getPrimaryColor());
                assertEquals("dragon", reloaded.getLogoId());
                assertEquals(new LogoPalette("#AAA111", "#BBB222", "#CCC333"), reloaded.getLogoPalette());
                assertEquals(0L, reloaded.getBalance());
                assertEquals(0L, jdbc.queryForObject(
                        "SELECT count(*) FROM club_economy_transactions WHERE club_id = ?", Long.class, reloaded.getId()));
                assertThrows(ClubAlreadyExistsException.class, () -> clubService.createClub(email, request));
                var articles = news.findPage(reloaded.getId(), 20, 0);
                assertEquals(1, articles.size());
                assertEquals("Un nouvel entraîneur au Coach FC !", articles.getFirst().title());
                assertEquals(java.time.LocalDate.of(2026, 8, 15), articles.getFirst().date());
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

        @Test
        void shouldInitializeAndPersistClubMatchConfiguration() {

                User owner = userRepository.saveAndFlush(
                                new User(
                                                "TacticsManager",
                                                "tactics@test.fr",
                                                "hashedPassword"));

                Club club = clubRepository.saveAndFlush(
                                new Club(
                                                owner,
                                                "Coach FC",
                                                "Coach Arena",
                                                "Montpellier",
                                                "France"));

                // Vérifier la configuration par défaut.
                String formation = jdbc.queryForObject("""
                                SELECT formation_code
                                FROM clubs
                                WHERE id = ?
                                """,
                                String.class,
                                club.getId());

                String tactic = jdbc.queryForObject("""
                                SELECT tactic_code
                                FROM clubs
                                WHERE id = ?
                                """,
                                String.class,
                                club.getId());

                assertEquals("F433", formation);
                assertEquals("BALANCED", tactic);

                // Simuler un changement de configuration.
                int updated = jdbc.update("""
                                UPDATE clubs
                                SET formation_code = ?,
                                    tactic_code = ?
                                WHERE id = ?
                                """,
                                "F352",
                                "FAST_COUNTER",
                                club.getId());

                assertEquals(1, updated);

                // Vérifier que la modification est enregistrée.
                var saved = jdbc.queryForMap(
                                "SELECT formation_code, tactic_code FROM clubs WHERE id = ?",
                                club.getId());

                assertEquals("F352", saved.get("formation_code"));
                assertEquals("FAST_COUNTER", saved.get("tactic_code"));
        }

        @Test
        void shouldPersistMatchConfigurationThroughJpa() {

                User owner = userRepository.saveAndFlush(
                                new User(
                                                "FormationManager",
                                                "formation-manager@test.fr",
                                                "hashedPassword"));

                Club club = new Club(
                                owner,
                                "Coach FC",
                                "Coach Arena",
                                "Montpellier",
                                "France");

                clubRepository.saveAndFlush(club);

                // Vérifier la configuration initiale.
                assertEquals(FormationCode.F433, club.getFormationCode());
                assertEquals(TacticCode.BALANCED, club.getTacticCode());

                // Changer les choix du club.
                club.changeMatchConfiguration(
                                FormationCode.F352,
                                TacticCode.FAST_COUNTER);

                clubRepository.saveAndFlush(club);

                // Vider le cache JPA pour forcer une relecture en base.
                entityManager.clear();

                Club reloaded = clubRepository
                                .findByOwner_Id(owner.getId())
                                .orElseThrow();

                assertEquals(
                                FormationCode.F352,
                                reloaded.getFormationCode());

                assertEquals(
                                TacticCode.FAST_COUNTER,
                                reloaded.getTacticCode());
        }

        @Test
        void shouldSaveFormationAndTactic() {

                String email = "configuration@test.fr";

                User owner = userRepository.saveAndFlush(
                                new User(
                                                "ConfigurationManager",
                                                email,
                                                "hashedPassword"));

                clubRepository.saveAndFlush(new Club(
                                owner,
                                "Coach FC",
                                "Coach Arena",
                                "Montpellier",
                                "France"));

                // Vérifier les valeurs par défaut.
                var initial = configurations.getConfiguration(email);

                assertEquals(FormationCode.F433, initial.formationCode());
                assertEquals(TacticCode.BALANCED, initial.tacticCode());

                // Changer uniquement la tactique.
                var request = new ClubMatchConfigurationService.MatchConfiguration(
                                FormationCode.F433,
                                TacticCode.HIGH_PRESS);

                configurations.updateConfiguration(email, request);

                entityManager.flush();
                entityManager.clear();

                // Vérifier que la tactique a bien été sauvegardée.
                var saved = configurations.getConfiguration(email);

                assertEquals(FormationCode.F433, saved.formationCode());
                assertEquals(TacticCode.HIGH_PRESS, saved.tacticCode());

                // Changer maintenant la formation ET la tactique.
                var newConfiguration = new ClubMatchConfigurationService.MatchConfiguration(
                                FormationCode.F352,
                                TacticCode.FAST_COUNTER);

                configurations.updateConfiguration(email, newConfiguration);

                entityManager.flush();
                entityManager.clear();

                // Vérifier que les nouveaux choix sont enregistrés en base.
                var updated = configurations.getConfiguration(email);

                assertEquals(FormationCode.F352, updated.formationCode());
                assertEquals(TacticCode.FAST_COUNTER, updated.tacticCode());

                // La configuration relue doit correspondre exactement
                // à celle demandée par l'utilisateur.
                assertEquals(newConfiguration, updated);
        }

        @Test
        void shouldKeepSameLineupWhenFormationChanges() {

                String email = "formation-lineup@test.fr";

                User owner = userRepository.saveAndFlush(
                                new User(
                                                "LineupFormationManager",
                                                email,
                                                "hashedPassword"));

                // Créer onze joueurs avec leurs postes.
                var positions = List.of(
                                "AG", "BU", "AD",
                                "MC", "MDC", "MOC",
                                "DG", "DC", "DC", "DD",
                                "G");

                var squad = IntStream.range(0, positions.size())
                                .mapToObj(index -> new Player(
                                                "Joueur formation " + index,
                                                positions.get(index),
                                                (short) 80))
                                .toList();

                squad.forEach(entityManager::persist);
                entityManager.flush();

                // Créer le club et lui attribuer ces joueurs.
                Club club = new Club(
                                owner,
                                "Coach FC",
                                "Coach Arena",
                                "Montpellier",
                                "France");

                club.applyPackRecruitment(Set.of(), squad);
                clubRepository.saveAndFlush(club);

                // Enregistrer la composition initiale en 4-3-3.
                var initialSlots = IntStream.range(0, 11)
                                .mapToObj(index -> new ClubLineupRepository.LineupSlot(
                                                index,
                                                squad.get(index).getId()))
                                .toList();

                lineupRepository.replaceClubLineup(
                                club.getId(),
                                initialSlots);

                var before = lineupRepository.findByClubId(
                                club.getId());

                // Passer du 4-3-3 au 3-5-2.
                var configuration = new ClubMatchConfigurationService.MatchConfiguration(
                                FormationCode.F352,
                                TacticCode.FAST_COUNTER);

                configurations.updateConfiguration(email, configuration);

                entityManager.flush();
                entityManager.clear();

                // La nouvelle formation est bien enregistrée.
                assertEquals(
                                configuration,
                                configurations.getConfiguration(email));

                // Mais les onze emplacements sont strictement inchangés.
                var after = lineupRepository.findByClubId(
                                club.getId());

                assertEquals(11, after.size());
                assertEquals(before, after);
        }

}
