package com.malo.coach.calendar;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.catalog.importer.FootballOrganizationImportService;
import com.malo.coach.catalog.importer.PlayerCatalogImportService;
import com.malo.coach.catalog.organization.RealClubRosterRepository;
import com.malo.coach.catalog.organization.RealClubRosterRepository.Roster;
import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {"coach.catalog.import.enabled=false", "coach.catalog.organizations-import.enabled=false"})
@Testcontainers
class CareerOpponentRosterIntegrationTest {

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CareerCalendarRepository calendar;
    @Autowired private CareerOpponentRosterService opponents;
    @Autowired private RealClubRosterRepository catalog;
    @Autowired private FootballOrganizationImportService organizations;
    @Autowired private PlayerCatalogImportService players;
    @Autowired private UserRepository users;
    @Autowired private ClubRepository clubs;

    @Test
    void retrievesAndAttachesMultipleClubsInDeterministicOrder() {
        long league = insertLeague();
        long first = insertPlayableClub(league, "Premier");
        long second = insertPlayableClub(league, "Deuxième");
        long empty = insertRealClub(league, "Sans joueurs");
        long career = insertCareerClub();
        long season = calendar.insertSeason(career, LocalDate.of(2026, 8, 15));

        var liveCatalog = catalog.findByClubIds(List.of(second, empty, first));
        assertEquals(List.of(first, second, empty), liveCatalog.stream().map(Roster::clubId).toList());
        assertEquals(league, liveCatalog.getFirst().leagueId());
        assertTrue(liveCatalog.getLast().players().isEmpty());
        assertEquals(List.of("Gardien", "Joueur 1", "Joueur 2"), liveCatalog.getFirst().players().stream()
                .limit(3).map(RealClubRosterRepository.CatalogPlayer::name).toList());

        var requested = List.of(second, first);
        var teams = opponents.createTeams(season, requested);
        assertEquals(teams, opponents.createTeams(season, requested));
        assertEquals(second, jdbc.queryForObject("SELECT real_club_id FROM career_teams WHERE id = ?",
                Long.class, teams.getFirst()));
        var stored = opponents.findPlayersByTeamIds(career, teams);
        assertEquals(2, stored.size());
        for (int index = 0; index < teams.size(); index++) {
            long realClub = requested.get(index);
            var expected = liveCatalog.stream().filter(roster -> roster.clubId() == realClub).findFirst().orElseThrow();
            assertEquals(expected.players(), stored.get(teams.get(index)).stream()
                    .map(player -> new RealClubRosterRepository.CatalogPlayer(player.catalogPlayerId(), player.name(),
                            player.naturalPosition(), player.overallRating())).toList());
        }
    }

    @Test
    void sharesOneSnapshotWhenTwoSeasonsAttachTheSameRealClubConcurrently() throws Exception {
        long realClub = insertPlayableClub(insertLeague(), "Adversaire commun");
        long career = insertCareerClub();
        long first = calendar.insertSeason(career, LocalDate.of(2026, 8, 15));
        long second = calendar.insertSeason(career, LocalDate.of(2027, 8, 15));
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstTeam = executor.submit(() -> {
                start.await();
                return opponents.createTeams(first, List.of(realClub)).getFirst();
            });
            var secondTeam = executor.submit(() -> {
                start.await();
                return opponents.createTeams(second, List.of(realClub)).getFirst();
            });
            start.countDown();
            long firstId = firstTeam.get(15, TimeUnit.SECONDS);
            long secondId = secondTeam.get(15, TimeUnit.SECONDS);
            var rosters = opponents.findPlayersByTeamIds(career, List.of(firstId, secondId));
            assertNotEquals(firstId, secondId);
            assertEquals(11, rosters.get(firstId).size());
            assertEquals(rosters.get(firstId), rosters.get(secondId));
        }
    }

    @Test
    void keepsSnapshotAndItsPlayerIdsAcrossSeasonsAndCatalogUpdates() {
        long league = insertLeague();
        long realClub = insertPlayableClub(league, "Nom initial");
        long destination = insertRealClub(league, "Autre club réel");
        var originalCatalog = catalog.findByClubIds(List.of(realClub)).getFirst();
        long recruited = originalCatalog.players().getFirst().catalogPlayerId();
        long career = insertCareerClub();
        long otherCareer = insertCareerClub();
        LocalDate start = LocalDate.of(2026, 8, 15);
        jdbc.update("INSERT INTO club_players (club_id, player_id) VALUES (?, ?)", career, recruited);

        long team = opponents.createTeams(calendar.insertSeason(career, start), List.of(realClub)).getFirst();
        var frozen = opponents.findPlayersByTeamIds(career, List.of(team)).get(team);
        assertEquals(recruited, frozen.getFirst().catalogPlayerId());
        assertTrue(opponents.findPlayersByTeamIds(otherCareer, List.of(team)).isEmpty());
        long otherTeam = opponents.createTeams(calendar.insertSeason(otherCareer, start), List.of(realClub)).getFirst();
        var otherPlayer = opponents.findPlayersByTeamIds(otherCareer, List.of(otherTeam)).get(otherTeam).getFirst();
        assertEquals(recruited, otherPlayer.catalogPlayerId());
        assertNotEquals(frozen.getFirst().snapshotPlayerId(), otherPlayer.snapshotPlayerId());

        jdbc.update("DELETE FROM club_players WHERE club_id = ? AND player_id = ?", career, recruited);
        jdbc.update("INSERT INTO club_players (club_id, player_id) VALUES (?, ?)",
                career, originalCatalog.players().get(1).catalogPlayerId());
        jdbc.update("UPDATE real_clubs SET name = 'Nouveau nom' WHERE id = ?", realClub);
        jdbc.update("UPDATE players SET name = 'Modifié', position = 'BU', overall_rating = 1, real_club_id = ? WHERE id = ?",
                destination, recruited);
        insertPlayer(realClub, "Nouvelle arrivée", "G", 90);

        assertNotEquals(originalCatalog, catalog.findByClubIds(List.of(realClub)).getFirst());
        long next = opponents.createTeams(calendar.insertSeason(career, start.plusYears(1)), List.of(realClub)).getFirst();
        assertNotEquals(team, next);
        assertEquals(frozen, opponents.findPlayersByTeamIds(career, List.of(team, next)).get(next));
        assertEquals("Nom initial", jdbc.queryForObject("SELECT name FROM career_teams WHERE id = ?", String.class, next));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM career_opponent_rosters WHERE career_club_id = ?",
                Integer.class, career));
    }

    @Test
    void leavesPilotTeamsUsableAndRejectsAnIncompleteCatalogWithoutCreatingASnapshot() {
        organizations.importPilot();
        players.importPilot();
        long city = jdbc.queryForObject("SELECT id FROM real_clubs WHERE name = 'Manchester City'", Long.class);
        long madrid = jdbc.queryForObject("SELECT id FROM real_clubs WHERE name = 'Real Madrid'", Long.class);
        long career = insertCareerClub();
        long season = calendar.insertSeason(career, LocalDate.of(2026, 8, 15));
        long pilot = calendar.insertTeam(season, "Union Nord", false);

        var cityRoster = catalog.findByClubIds(List.of(city)).getFirst();
        assertEquals(1, cityRoster.players().size());
        assertFalse(cityRoster.canFieldEleven());
        assertTrue(catalog.findByClubIds(List.of(madrid)).getFirst().canFieldEleven());
        assertThrows(IllegalArgumentException.class, () -> opponents.createTeams(season, List.of(madrid, city)));
        assertThrows(IllegalArgumentException.class, () -> opponents.createTeams(season, List.of(madrid, Long.MAX_VALUE)));
        assertThrows(IllegalArgumentException.class, () -> opponents.createTeams(season, List.of(madrid, madrid)));
        assertEquals(List.of(pilot), jdbc.queryForList("SELECT id FROM career_teams WHERE season_id = ?", Long.class, season));
        assertTrue(opponents.findPlayersByTeamIds(career, List.of(pilot)).isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM career_opponent_rosters WHERE career_club_id = ?",
                Integer.class, career));
    }

    @Test
    void rejectsDuplicateSnapshotsPlayersAndInvalidTeamReferences() {
        long realClub = insertPlayableClub(insertLeague(), "Catalogue");
        long career = insertCareerClub();
        long season = calendar.insertSeason(career, LocalDate.of(2026, 8, 15));
        long otherSeason = calendar.insertSeason(insertCareerClub(), LocalDate.of(2026, 8, 15));
        long team = opponents.createTeams(season, List.of(realClub)).getFirst();
        long player = opponents.findPlayersByTeamIds(career, List.of(team)).get(team).getFirst().catalogPlayerId();
        var insertSnapshotPlayer = """
                INSERT INTO career_opponent_players
                    (career_club_id, real_club_id, catalog_player_id, player_name, natural_position, overall_rating)
                VALUES (?, ?, ?, 'Joueur', 'MC', 70)
                """;
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insertSnapshotPlayer, career, realClub, player));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(insertSnapshotPlayer, career, realClub, Long.MAX_VALUE));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO career_opponent_rosters VALUES (?, ?, 'Doublon')
                """, career, realClub));
        var insertTeam = """
                INSERT INTO career_teams (season_id, name, player_controlled, opponent_career_club_id, real_club_id)
                VALUES (?, 'Équipe invalide', ?, ?, ?)
                """;
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insertTeam, otherSeason, false, career, realClub));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insertTeam, season, true, career, realClub));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insertTeam, season, false, career, realClub));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(insertTeam, season, false, career, Long.MAX_VALUE));
        assertEquals(1, jdbc.update("DELETE FROM clubs WHERE id = ?", career));
        assertTrue(opponents.findPlayersByTeamIds(career, List.of(team)).isEmpty());
    }

    private long insertCareerClub() {
        String identity = UUID.randomUUID().toString();
        var user = users.saveAndFlush(new User(identity, identity + "@test.example", "hash"));
        return clubs.saveAndFlush(new Club(user, "Club du joueur", "Stade", "Ville", "France")).getId();
    }

    private long insertLeague() {
        return jdbc.queryForObject("""
                INSERT INTO leagues (name, country, division_level) VALUES ('Championnat', 'France', 1) RETURNING id
                """, Long.class);
    }

    private long insertRealClub(long league, String name) {
        return jdbc.queryForObject("INSERT INTO real_clubs (name, league_id) VALUES (?, ?) RETURNING id",
                Long.class, name, league);
    }

    private long insertPlayableClub(long league, String name) {
        long club = insertRealClub(league, name);
        for (int index = 1; index <= 10; index++) {
            insertPlayer(club, "Joueur " + index, index == 1 ? "MG" : "DC", 70);
        }
        insertPlayer(club, "Gardien", "G", 81);
        return club;
    }

    private void insertPlayer(long club, String name, String position, int rating) {
        jdbc.update("INSERT INTO players (name, position, overall_rating, real_club_id) VALUES (?, ?, ?, ?)",
                name, position, rating, club);
    }
}
