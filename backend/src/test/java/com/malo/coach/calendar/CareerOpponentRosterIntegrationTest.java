package com.malo.coach.calendar;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.catalog.importer.FootballOrganizationImportService;
import com.malo.coach.catalog.importer.PlayerCatalogImportService;
import com.malo.coach.catalog.organization.RealClubRosterRepository;
import com.malo.coach.catalog.organization.RealClubRosterRepository.Roster;
import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {"coach.catalog.import.enabled=false", "coach.catalog.organizations-import.enabled=false",
        "coach.champions-league.enabled=false",
        "coach.europa-league.enabled=false"})
@Testcontainers
class CareerOpponentRosterIntegrationTest {

    @Autowired private CareerSeasonService seasons;
    @Autowired private CareerMatchSimulationService simulation;
    @Autowired private LiveMatchSessionService live;
    @Autowired private ChampionsLeagueDrawService championsLeagueDraw;
    @Autowired private ChampionsLeagueCalendarService europeanCalendar;
    @Autowired private ChampionsLeagueCalendarRepository european;
    @Autowired private EntityManager entities;

    @Test
    @Transactional
    void preparesChampionsLeagueDrawFromCatalogWithoutChangingTheNationalSeason() {
        long domesticLeague = jdbc.queryForObject("""
                INSERT INTO leagues (name, country, division_level) VALUES ('C1 France', 'France', 1) RETURNING id
                """, Long.class);
        var rankings = new LinkedHashMap<Long, List<Long>>();
        for (String country : List.of("France", "Angleterre", "Allemagne", "Espagne", "Italie")) {
            long league = country.equals("France") ? domesticLeague : jdbc.queryForObject("""
                    INSERT INTO leagues (name, country, division_level) VALUES (?, ?, 1) RETURNING id
                    """, Long.class, "C1 " + country, country);
            List<Long> ranking = new ArrayList<>();
            for (int index = 0; index < 7; index++) {
                String name = country + " C1 " + index;
                ranking.add(insertPlayableClub(league, name));
            }
            rankings.put(league, ranking.reversed());
        }

        String email = "coach-c1@example.test";
        var user = users.saveAndFlush(new User("Coach C1", email, "hash"));
        clubs.saveAndFlush(new Club(user, "Coach C1 FC", "Stade", "Ville", "France"));
        long seasonId = seasons.initializePilotSeason(email).seasonId();
        var nextMatch = seasons.findNextMatch(email);
        var cup = seasons.findNationalCupMatches(email);

        var draw = championsLeagueDraw.prepare(domesticLeague, true, rankings, new Random(42));
        assertEquals(24, draw.participants().size());
        assertEquals(72, draw.fixtures().size());
        assertEquals(rankings.get(domesticLeague).subList(0, 3), draw.participants().stream()
                .filter(p -> p.leagueId() == domesticLeague && !p.playerControlled())
                .map(ChampionsLeagueDrawService.Participant::realClubId).toList());
        assertEquals(List.of("NATIONAL_CUP", "PILOT_LEAGUE"), jdbc.queryForList("""
                SELECT code FROM career_competitions WHERE season_id = ? ORDER BY code
                """, String.class, seasonId));
        assertEquals(nextMatch, seasons.findNextMatch(email));
        assertEquals(cup, seasons.findNationalCupMatches(email));
    }

    @Test
    @Transactional
    void persistsTheEuropeanPlanAndKeepsNationalSchedulingAndCareerSnapshots() {
        var rankings = new LinkedHashMap<Long, List<Long>>();
        for (String country : List.of("France", "England", "Germany", "Spain", "Italy")) {
            long league = jdbc.queryForObject("""
                    INSERT INTO leagues (name, country, division_level) VALUES (?, ?, 1) RETURNING id
                    """, Long.class, "C1 persistance " + country, country);
            List<Long> ranking = new ArrayList<>();
            for (int index = 0; index < 7; index++) {
                ranking.add(insertPlayableClub(league, "C1 persistance " + country + " " + index));
            }
            rankings.put(league, ranking.reversed());
        }
        long domesticLeague = rankings.firstEntry().getKey();
        var supplied = new LinkedHashMap<>(rankings);
        supplied.remove(supplied.lastEntry().getKey()); // Ce championnat utilise le classement simulé.
        String email = "coach-c1-plan@example.test";
        var user = users.saveAndFlush(new User("Coach C1 plan", email, "hash"));
        long clubId = clubs.saveAndFlush(new Club(user, "C1 Plan FC", "Stade", "Ville", "France")).getId();
        long seasonId = seasons.initializePilotSeason(email).seasonId();
        var next = seasons.findNextMatch(email);
        var cup = seasons.findNationalCupMatches(email);
        var domesticClubs = calendar.findRealOpponentIds(seasonId);
        var domesticStandings = calendar.findPilotLeagueStandings(seasonId);

        assertTrue(europeanCalendar.find(seasonId).isEmpty());
        var plan = europeanCalendar.prepare(seasonId, domesticLeague, rankings.keySet(), true, supplied, new Random(42));
        assertEquals(plan, europeanCalendar.find(seasonId).orElseThrow());
        assertEquals(plan, europeanCalendar.prepare(seasonId, domesticLeague, rankings.keySet(), false, supplied,
                new Random(99)));
        assertEquals(24, plan.participants().size());
        assertEquals(24, plan.participants().stream().map(ChampionsLeagueCalendarRepository.Participant::teamId).distinct().count());
        for (long league : rankings.keySet()) {
            assertEquals(league == domesticLeague ? 4 : 5,
                    plan.participants().stream().filter(p -> p.leagueId() == league).count());
            if (supplied.containsKey(league)) {
                assertEquals(Set.copyOf(supplied.get(league).subList(0, league == domesticLeague ? 3 : 5)),
                        realParticipants(plan, league));
            }
        }
        assertEquals(1, plan.participants().stream().filter(p -> p.realClubId() == null).count());
        assertEquals(72, plan.fixtures().size());
        for (int round = 1; round <= 6; round++) {
            int matchday = round;
            assertEquals(12, plan.fixtures().stream().filter(f -> f.round() == matchday).count());
        }
        assertEquals(List.of("LEAGUE", "LEAGUE", "LEAGUE", "LEAGUE", "LEAGUE", "LEAGUE", "ROUND_OF_16",
                "ROUND_OF_16", "QUARTER_FINAL", "QUARTER_FINAL", "SEMI_FINAL", "SEMI_FINAL", "FINAL"),
                plan.matchdays().stream().map(ChampionsLeagueCalendarRepository.Matchday::phase).toList());
        assertEquals(List.of(1, 1, 1, 1, 1, 1, 1, 2, 1, 2, 1, 2, 1),
                plan.matchdays().stream().map(ChampionsLeagueCalendarRepository.Matchday::leg).toList());
        assertEquals(0, jdbc.queryForObject("""
                SELECT count(*) FROM (
                    SELECT f.scheduled_on, t.team_id
                    FROM career_fixtures f
                    CROSS JOIN LATERAL (VALUES (f.home_team_id), (f.away_team_id)) t(team_id)
                    WHERE f.season_id = ? GROUP BY f.scheduled_on, t.team_id HAVING count(*) > 1
                ) conflicts
                """, Integer.class, seasonId));
        assertEquals(0, jdbc.queryForObject("""
                SELECT count(*) FROM career_competition_matchdays d JOIN career_fixtures f
                  ON f.scheduled_on = d.scheduled_on AND f.competition_id <> d.competition_id
                WHERE d.competition_id = ? AND f.season_id = ?
                """, Integer.class, plan.competitionId(), seasonId));
        assertEquals(next, seasons.findNextMatch(email));
        assertEquals(cup, seasons.findNationalCupMatches(email));
        assertEquals(domesticStandings, calendar.findPilotLeagueStandings(seasonId));
        assertEquals(domesticClubs, calendar.findRealOpponentIds(seasonId));

        var foreignLeague = supplied.keySet().stream().filter(id -> id != domesticLeague).findFirst().orElseThrow();
        var realClub = rankings.get(foreignLeague).getFirst();
        var snapshotIds = snapshotIds(clubId, realClub);
        assertEquals(11, snapshotIds.size());
        finishNationalSeason(seasonId, true);
        assertTrue(calendar.isSeasonCompleted(seasonId));
        assertTrue(seasons.findNextMatch(email).isEmpty());
        var firstOfficialRanking = calendar.findRankedRealLeagueClubs(seasonId);
        assertNotEquals(rankings.get(domesticLeague), firstOfficialRanking);
        long secondSeason = seasons.startNextSeason(email).seasonId();
        assertEquals(domesticClubs, calendar.findRealOpponentIds(secondSeason));
        assertTrue(europeanCalendar.find(secondSeason).isEmpty());
        var second = europeanCalendar.prepare(secondSeason, domesticLeague, rankings.keySet(), false, rankings, new Random(42));
        assertEquals(1, second.participants().stream().filter(p -> p.realClubId() == null).count());
        assertEquals(Set.copyOf(firstOfficialRanking.subList(0, 3)), realParticipants(second, domesticLeague));
        assertEquals(firstOfficialRanking, european.findRankings(secondSeason).get(domesticLeague));
        assertEquals(snapshotIds, snapshotIds(clubId, realClub));
        assertEquals(plan, europeanCalendar.find(seasonId).orElseThrow());

        finishNationalSeason(secondSeason, false);
        var secondOfficialRanking = calendar.findRankedRealLeagueClubs(secondSeason);
        long thirdSeason = seasons.startNextSeason(email).seasonId();
        var third = europeanCalendar.prepare(thirdSeason, domesticLeague, rankings.keySet(), true, rankings, new Random(42));
        assertEquals(24, third.participants().size());
        assertTrue(third.participants().stream().noneMatch(p -> p.realClubId() == null));
        assertEquals(Set.copyOf(secondOfficialRanking.subList(0, 4)), realParticipants(third, domesticLeague));
        assertEquals(secondOfficialRanking, european.findRankings(thirdSeason).get(domesticLeague));
        assertEquals(firstOfficialRanking, european.findRankings(secondSeason).get(domesticLeague));
    }

    private static Set<Long> realParticipants(ChampionsLeagueCalendarRepository.Plan plan, long league) {
        return Set.copyOf(plan.participants().stream().filter(p -> p.leagueId() == league && p.realClubId() != null)
                .map(ChampionsLeagueCalendarRepository.Participant::realClubId).toList());
    }

    private List<Long> snapshotIds(long careerClub, long realClub) {
        return jdbc.queryForList("""
                SELECT id FROM career_opponent_players WHERE career_club_id = ? AND real_club_id = ? ORDER BY id
                """, Long.class, careerClub, realClub);
    }

    private void finishNationalSeason(long seasonId, boolean playerWins) {
        jdbc.update("""
                UPDATE career_fixtures f
                SET home_goals = CASE WHEN h.player_controlled = ? THEN 1 ELSE 0 END,
                    away_goals = CASE WHEN h.player_controlled = ? THEN 0 ELSE 1 END
                FROM career_competitions c, career_teams h
                WHERE f.competition_id = c.id AND c.calendar_enabled
                  AND f.home_team_id = h.id AND f.season_id = ?
                """, playerWins, playerWins, seasonId);
        long cup = jdbc.queryForObject("""
                SELECT id FROM career_competitions WHERE season_id = ? AND code = 'NATIONAL_CUP'
                """, Long.class, seasonId);
        var teams = jdbc.queryForList("SELECT id FROM career_teams WHERE season_id = ? ORDER BY id LIMIT 2", Long.class, seasonId);
        var date = calendar.findLatestSeason(jdbc.queryForObject("SELECT club_id FROM career_seasons WHERE id = ?",
                Long.class, seasonId)).orElseThrow().startsOn().plusWeeks(12).plusDays(4);
        calendar.insertNationalCupFixture(seasonId, cup, 3, 1, date, teams.getFirst(), teams.getLast());
        jdbc.update("UPDATE career_fixtures SET home_goals = 1, away_goals = 0 WHERE competition_id = ? AND round_no = 3", cup);
    }

    @Test
    void rollsBackCareerWhenOpponentSnapshotCannotBeWritten() {
        String email = "activation-rollback@example.test";
        long league = jdbc.queryForObject("""
                INSERT INTO leagues (name, country, division_level) VALUES ('Rollback OPP', 'France', 1) RETURNING id
                """, Long.class);
        for (int i = 0; i < 7; i++) insertPlayableClub(league, "Rollback " + i);
        var user = users.saveAndFlush(new User("Coach OPP rollback", email, "hash"));
        long career = clubs.saveAndFlush(new Club(user, "Rollback FC", "Stade", "Ville", "France")).getId();
        jdbc.execute("ALTER TABLE career_opponent_players ADD CONSTRAINT test_reject_career_snapshot "
                + "CHECK (career_club_id <> " + career + ")");
        try {
            assertThrows(DataIntegrityViolationException.class, () -> seasons.initializePilotSeason(email));
            assertTrue(calendar.findLatestSeason(career).isEmpty());
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM career_opponent_players WHERE career_club_id = ?",
                    Integer.class, career));
        } finally {
            jdbc.execute("ALTER TABLE career_opponent_players DROP CONSTRAINT test_reject_career_snapshot");
            jdbc.update("DELETE FROM players WHERE real_club_id IN (SELECT id FROM real_clubs WHERE league_id = ?)", league);
            jdbc.update("DELETE FROM real_clubs WHERE league_id = ?", league);
            jdbc.update("DELETE FROM leagues WHERE id = ?", league);
            clubs.deleteById(career);
            users.delete(user);
        }
    }

    @ParameterizedTest
    @CsvSource({"France, France", "Angleterre, Angleterre",
            "Allemagne, Allemagne", "Espagne, Espagne", "Italie, Italy"})
    @Transactional
    void initializesRealSeasonsAndKeepsTheDraw(String country, String catalogCountry) {
        long league = jdbc.queryForObject("""
                INSERT INTO leagues (name, country, division_level) VALUES ('Championnat OPP', ?, 1) RETURNING id
                """, Long.class, catalogCountry);
        for (int i = 0; i < 8; i++) insertPlayableClub(league, "Adversaire " + i);
        insertRealClub(league, "Effectif incomplet");
        var user = users.saveAndFlush(new User("Coach OPP", "activation@example.test", "hash"));
        var club = new Club(user, "Coach FC", "Stade", "Ville", country);
        long career = clubs.saveAndFlush(club).getId();
        var draw = seasons.selectOpponents(country, new Random(42));
        assertEquals(draw, seasons.selectOpponents(country, new Random(42)));
        var season = seasons.initializePilotSeason("activation@example.test");
        assertEquals(season.seasonId(), seasons.initializePilotSeason("activation@example.test").seasonId());
        long id = season.seasonId();
        var selected = calendar.findRealOpponentIds(id);
        assertEquals(7, selected.stream().distinct().count());
        assertEquals(7, jdbc.queryForObject("""
                SELECT count(*) FROM career_teams t JOIN real_clubs c ON c.id = t.real_club_id
                WHERE t.season_id = ? AND c.league_id = ? AND c.name <> 'Effectif incomplet'
                """, Integer.class, id, league));
        assertEquals(77, jdbc.queryForObject("SELECT count(*) FROM career_opponent_players WHERE career_club_id = ?",
                Integer.class, career));
        assertEquals(56, jdbc.queryForObject("SELECT count(*) FROM career_fixtures WHERE season_id = ? AND cup_slot IS NULL",
                Integer.class, id));
        assertEquals(14, jdbc.queryForObject("SELECT count(DISTINCT round_no) FROM career_fixtures WHERE season_id = ? AND cup_slot IS NULL",
                Integer.class, id));
        assertEquals(4, jdbc.queryForObject("""
                SELECT count(*) FROM career_fixtures f JOIN career_teams h ON h.id=f.home_team_id
                JOIN career_teams a ON a.id=f.away_team_id WHERE f.season_id=? AND f.cup_slot IS NOT NULL
                AND (h.real_club_id IS NOT NULL OR h.player_controlled)
                AND (a.real_club_id IS NOT NULL OR a.player_controlled)
                """, Integer.class, id));

        if (country.equals("Italie")) {
            // Les jeux de données des tests de snapshots ne font pas partie de cette sélection.
            jdbc.update("UPDATE leagues SET division_level = 2 WHERE id <> ? AND division_level = 1", league);
            for (String foreign : List.of("France", "Angleterre", "Allemagne", "Espagne")) {
                long division = jdbc.queryForObject("""
                        INSERT INTO leagues (name, country, division_level) VALUES (?, ?, 1) RETURNING id
                        """, Long.class, foreign, foreign);
                insertPlayableClub(division, foreign + " A");
                insertPlayableClub(division, foreign + " B");
            }
            jdbc.update("""
                    INSERT INTO club_players (club_id, player_id)
                    SELECT ?, id FROM players WHERE real_club_id = ?
                    """, career, selected.getFirst());
            entities.clear();
            long firstMatch = seasons.findNextMatch("activation@example.test").orElseThrow().matchId();
            simulation.playMatch("activation@example.test", firstMatch);
            assertEquals(4, jdbc.queryForObject("SELECT count(*) FROM career_fixtures WHERE season_id=? AND round_no=1 AND cup_slot IS NULL AND home_goals IS NOT NULL", Integer.class, id));
            long secondMatch = seasons.findNextMatch("activation@example.test").orElseThrow().matchId();
            var kickoff = live.start("activation@example.test", secondMatch);
            assertEquals(11, kickoff.opponent().opponentIdentities().size());
            assertEquals(kickoff, live.start("activation@example.test", secondMatch));
            live.advance("activation@example.test", secondMatch, 99);
            live.finish("activation@example.test", secondMatch);

            jdbc.update("UPDATE career_fixtures SET home_goals=1, away_goals=0 WHERE season_id=? AND home_goals IS NULL", id);
            long cup = jdbc.queryForObject("SELECT id FROM career_competitions WHERE season_id=? AND code='NATIONAL_CUP'", Long.class, id);
            var cupTeams = jdbc.queryForList("SELECT id FROM career_teams WHERE season_id=? ORDER BY id LIMIT 2", Long.class, id);
            calendar.insertNationalCupFixture(id, cup, 3, 1, LocalDate.of(2027, 1, 1), cupTeams.getFirst(), cupTeams.getLast());
            jdbc.update("UPDATE career_fixtures SET home_goals=1, away_goals=0 WHERE competition_id=? AND round_no=3", cup);
            long next = seasons.startNextSeason("activation@example.test").seasonId();
            assertEquals(new HashSet<>(selected), new HashSet<>(calendar.findRealOpponentIds(next)));
            assertEquals(165, jdbc.queryForObject("SELECT count(*) FROM career_opponent_players WHERE career_club_id=?", Integer.class, career));
        }
    }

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
