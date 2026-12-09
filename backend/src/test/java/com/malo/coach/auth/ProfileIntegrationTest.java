package com.malo.coach.auth;

import com.malo.coach.support.IsolatedPostgres;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"coach.catalog.import.enabled=false", "coach.catalog.organizations-import.enabled=false",
        "coach.calendar.full-season-adoption=false", "coach.champions-league.enabled=false",
        "coach.europa-league.enabled=false"})
@AutoConfigureMockMvc
@IsolatedPostgres
class ProfileIntegrationTest {

    private static final String PROFILE = "/api/profile";
    private static final String PASSWORD = "profile-test-password";

    @Autowired MockMvc api;
    @Autowired JdbcClient jdbc;
    @Autowired TransactionTemplate transaction;
    @Autowired ProfileService profiles;

    @Test
    void readsAndRenamesOnlyTheAuthenticatedAccountAndRequiresCsrf() throws Exception {
        register("Renamer");
        register("Existing");
        var session = login("Renamer", PASSWORD);
        api.perform(get(PROFILE)).andExpect(status().isForbidden());
        api.perform(put(PROFILE + "/username").session(session)).andExpect(status().isForbidden());
        api.perform(get(PROFILE).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("Renamer"))
                .andExpect(jsonPath("$.email").value(email("Renamer")))
                .andExpect(jsonPath("$.createdAt").isString()).andExpect(jsonPath("$.passwordHash").doesNotExist());
        json(put(PROFILE + "/username").session(session), """
                {"username":" a "}""").andExpect(status().isBadRequest());
        json(put(PROFILE + "/username").session(session), """
                {"username":" Existing "}""").andExpect(status().isConflict());
        json(put(PROFILE + "/username").session(session), """
                {"username":" NewName ","email":"different@example.test"}""").andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("NewName"))
                .andExpect(jsonPath("$.email").value(email("Renamer")));
        api.perform(get("/api/auth/me").session(session)).andExpect(content().string(email("Renamer")));
    }

    @Test
    void changesPasswordAndRevokesBothSessionsWhileKeepingOtherAccountsConnected() throws Exception {
        register("PasswordOwner");
        register("PasswordOther");
        var first = login("PasswordOwner", PASSWORD);
        var second = login("PasswordOwner", PASSWORD);
        var other = login("PasswordOther", PASSWORD);
        var change = PROFILE + "/password";
        json(put(change).session(first), """
                {"currentPassword":"incorrect","newPassword":"new-profile-password"}""")
                .andExpect(status().isUnauthorized());
        json(put(change).session(first), """
                {"currentPassword":"profile-test-password","newPassword":"short"}""")
                .andExpect(status().isBadRequest());
        api.perform(get(PROFILE).session(second)).andExpect(status().isOk());
        json(put(change).session(first), """
                {"currentPassword":"profile-test-password","newPassword":"new-profile-password"}""")
                .andExpect(status().isNoContent());
        assertTrue(first.isInvalid());
        api.perform(get("/api/auth/me").session(second)).andExpect(status().isForbidden());
        assertTrue(second.isInvalid());
        api.perform(get(PROFILE).session(other)).andExpect(status().isOk());
        loginAttempt("PasswordOwner", PASSWORD).andExpect(status().isUnauthorized());
        api.perform(get(PROFILE).session(login("PasswordOwner", "new-profile-password")))
                .andExpect(status().isOk());
    }

    @Test
    void existingAccountsGetDefaultsAndPreferencesAreValidatedAndPersisted() throws Exception {
        register("PreferencesOwner");
        register("PreferencesOther");
        var route = PROFILE + "/preferences";
        var session = login("PreferencesOwner", PASSWORD);
        api.perform(get(route).session(session)).andExpect(status().isOk()).andExpect(content().json("""
                {"matchSpeed":1,"ballonOrAnimation":true,"reducedMotion":false,
                 "confirmQuickSimulation":false,"packNotifications":false}
                """));
        String updated = """
                {"matchSpeed":4,"ballonOrAnimation":false,"reducedMotion":true,
                 "confirmQuickSimulation":true,"packNotifications":true}
                """;
        for (String invalid : new String[]{"3", "2.5", "\"2\"", "null"}) {
            json(put(route).session(session), updated.replace("4", invalid)).andExpect(status().isBadRequest());
        }
        json(put(route).session(session), "{\"matchSpeed\":2}").andExpect(status().isBadRequest());
        json(put(route).session(session), updated.replace("\"reducedMotion\":true", "\"reducedMotion\":\"true\""))
                .andExpect(status().isBadRequest());
        json(put(route).session(session), updated).andExpect(status().isOk()).andExpect(content().json(updated));
        api.perform(get(route).session(login("PreferencesOwner", PASSWORD))).andExpect(content().json(updated));
        api.perform(get(route).session(login("PreferencesOther", PASSWORD))).andExpect(jsonPath("$.matchSpeed").value(1));
    }

    @Test
    void deletesCareerAtomicallyAndRevokesSessionsEvenIfTheEmailIsReused() throws Exception {
        register("Deleting");
        register("Survivor");
        var first = login("Deleting", PASSWORD);
        var second = login("Deleting", PASSWORD);
        var third = login("Deleting", PASSWORD);
        var survivor = login("Survivor", PASSWORD);
        long owner = accountId("Deleting");
        long club = createSeason(owner, first);
        long otherClub = createSeason(accountId("Survivor"), survivor);
        long player = jdbc.sql("INSERT INTO players(name, position, overall_rating) VALUES ('Profil catalogue','DC',60) RETURNING id")
                .query(Long.class).single();
        for (long id : new long[]{club, otherClub}) {
            jdbc.sql("INSERT INTO club_players(club_id, player_id) VALUES (?, ?)").param(id).param(player).update();
            jdbc.sql("INSERT INTO club_lineup_slots(club_id, slot_index, player_id) VALUES (?, 0, ?)")
                    .param(id).param(player).update();
        }
        long realClub = seedCareerRelations(club, player);
        assertTrue(seasons(club) > 0);
        api.perform(delete(PROFILE).session(first)).andExpect(status().isForbidden());
        json(delete(PROFILE).session(first), """
                {"currentPassword":"profile-test-password","confirmed":false}""").andExpect(status().isBadRequest());
        json(delete(PROFILE).session(first), """
                {"currentPassword":"incorrect","confirmed":true}""").andExpect(status().isUnauthorized());

        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            profiles.delete(new SessionAccount(owner, email("Deleting"), 0), PASSWORD);
            assertEquals(0, seasons(club));
            throw new IllegalStateException("rollback de test");
        }));
        assertTrue(seasons(club) > 0);
        api.perform(get(PROFILE).session(first)).andExpect(status().isOk());

        json(delete(PROFILE).session(first), """
                {"currentPassword":"profile-test-password","confirmed":true}""").andExpect(status().isNoContent());
        assertTrue(first.isInvalid());
        api.perform(get(PROFILE).session(second)).andExpect(status().isForbidden());
        assertEquals(0, seasons(club));
        assertTrue(seasons(otherClub) > 0);
        assertEquals(1, count("SELECT count(*) FROM players WHERE id = ?", player));
        assertEquals(1, count("SELECT count(*) FROM real_clubs WHERE id = ?", realClub));
        assertEquals(0, count("SELECT count(*) FROM career_opponent_rosters WHERE career_club_id = ?", club));
        assertEquals(0, count("SELECT count(*) FROM club_lineup_slots WHERE club_id = ?", club));
        assertEquals(1, count("SELECT count(*) FROM club_lineup_slots WHERE club_id = ?", otherClub));
        api.perform(get(PROFILE).session(survivor)).andExpect(status().isOk());
        register("Deleting");
        assertNotEquals(owner, accountId("Deleting"));
        api.perform(get(PROFILE).session(third)).andExpect(status().isForbidden());
    }

    private long seedCareerRelations(long club, long player) {
        long league = jdbc.sql("""
                INSERT INTO leagues(name, country, division_level) VALUES ('Profil catalogue', 'France', 1) RETURNING id
                """).query(Long.class).single();
        long realClub = jdbc.sql("INSERT INTO real_clubs(name, league_id) VALUES ('Adversaire catalogue', ?) RETURNING id")
                .param(league).query(Long.class).single();
        jdbc.sql("INSERT INTO career_opponent_rosters VALUES (?, ?, 'Adversaire figé')")
                .param(club).param(realClub).update();
        jdbc.sql("""
                INSERT INTO career_opponent_players
                    (career_club_id, real_club_id, catalog_player_id, player_name, natural_position, overall_rating)
                VALUES (?, ?, ?, 'Joueur figé', 'DC', 60)
                """).param(club).param(realClub).param(player).update();
        jdbc.sql("""
                UPDATE career_teams SET opponent_career_club_id = ?, real_club_id = ?
                WHERE id = (SELECT t.id FROM career_teams t JOIN career_seasons s ON t.season_id = s.id
                    WHERE s.club_id = ? AND NOT t.player_controlled ORDER BY t.id LIMIT 1)
                """).param(club).param(realClub).param(club).update();
        long fixture = jdbc.sql("""
                SELECT f.id FROM career_fixtures f JOIN career_seasons s ON s.id = f.season_id
                WHERE s.club_id = ? ORDER BY f.id LIMIT 1
                """).param(club).query(Long.class).single();
        jdbc.sql("INSERT INTO career_live_match_sessions(fixture_id, kickoff) VALUES (?, '{}'::jsonb)")
                .param(fixture).update();
        jdbc.sql("INSERT INTO career_match_coverage(fixture_id, source) VALUES (?, 'QUICK')")
                .param(fixture).update();
        jdbc.sql("""
                INSERT INTO career_match_performances(fixture_id, team_id, player_number, player_name, position, minutes, goals)
                SELECT id, home_team_id, ?, 'Joueur de test', 'DC', 90, 0 FROM career_fixtures WHERE id = ?
                """).param(player).param(fixture).update();
        long cup = jdbc.sql("""
                UPDATE career_competitions SET national_cup_team_count = 18
                WHERE code = 'NATIONAL_CUP' AND season_id = (SELECT id FROM career_seasons WHERE club_id = ?)
                RETURNING id
                """).param(club).query(Long.class).single();
        jdbc.sql("INSERT INTO career_national_cup_dates VALUES (?, 18, 4, DATE '2027-05-01')")
                .param(cup).update();
        jdbc.sql("""
                INSERT INTO career_national_cup_seeds(season_id, competition_id, seed_slot, team_id)
                SELECT season_id, ?, 1, home_team_id FROM career_fixtures WHERE id = ?
                """).param(cup).param(fixture).update();
        jdbc.sql("""
                INSERT INTO career_fixtures(season_id, competition_id, round_no, scheduled_on, home_team_id,
                    away_team_id, cup_slot, full_cup_team_count)
                SELECT season_id, ?, 4, DATE '2027-05-01', home_team_id, away_team_id, 1, 18
                FROM career_fixtures WHERE id = ?
                """).param(cup).param(fixture).update();
        return realClub;
    }

    @Test
    void deletionWaitsForAnInFlightGameWrite() throws Exception {
        register("Concurrent");
        long owner = accountId("Concurrent");
        long club = createSeason(owner, login("Concurrent", PASSWORD));
        var started = new CountDownLatch(1);
        try (var worker = Executors.newSingleThreadExecutor()) {
            var deletion = transaction.execute(status -> {
                jdbc.sql("SELECT id FROM clubs WHERE id = ? FOR UPDATE").param(club).query(Long.class).single();
                var request = worker.submit(() -> {
                    started.countDown();
                    profiles.delete(new SessionAccount(owner, email("Concurrent"), 0), PASSWORD);
                });
                assertDoesNotThrow(() -> assertTrue(started.await(5, TimeUnit.SECONDS)));
                assertThrows(TimeoutException.class, () -> request.get(200, TimeUnit.MILLISECONDS));
                jdbc.sql("UPDATE clubs SET balance = balance + 1 WHERE id = ?").param(club).update();
                return request;
            });
            assertNotNull(deletion);
            deletion.get(10, TimeUnit.SECONDS);
        }
        assertEquals(0, count("SELECT count(*) FROM users WHERE id = ?", owner));
        assertEquals(0, seasons(club));
    }

    private long createSeason(long owner, MockHttpSession session) throws Exception {
        long club = transaction.execute(status -> {
            long id = jdbc.sql("""
                    INSERT INTO clubs(user_id, name, stadium_name, city, country, home_kit_id)
                    VALUES (?, 'Recette Profil', 'Stade Test', 'Paris', 'France', 'classique') RETURNING id
                    """).param(owner).query(Long.class).single();
            jdbc.sql("""
                    INSERT INTO club_kits VALUES (?, 'classique', '#123456', '#456789', '#FFFFFF')
                    """).param(id).update();
            return id;
        });
        json(post("/api/clubs/me/calendar/season").session(session), "{}").andExpect(status().isCreated());
        return club;
    }

    private long accountId(String name) {
        return jdbc.sql("SELECT id FROM users WHERE email = ?").param(email(name)).query(Long.class).single();
    }

    private int seasons(long club) {
        return count("SELECT count(*) FROM career_seasons WHERE club_id = ?", club);
    }

    private int count(String sql, long id) {
        return jdbc.sql(sql).param(id).query(Integer.class).single();
    }

    private void register(String name) throws Exception {
        json(post("/api/auth/register"), """
                {"username":"%s","email":"%s","password":"%s"}""".formatted(name, email(name), PASSWORD))
                .andExpect(status().isCreated());
    }

    private MockHttpSession login(String name, String password) throws Exception {
        return (MockHttpSession) loginAttempt(name, password).andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    private ResultActions loginAttempt(String name, String password) throws Exception {
        return json(post("/api/auth/login"), """
                {"email":"%s","password":"%s"}""".formatted(email(name), password));
    }

    private static String email(String name) {
        return name.toLowerCase(java.util.Locale.ROOT) + "@example.test";
    }

    private ResultActions json(MockHttpServletRequestBuilder request, String payload) throws Exception {
        return api.perform(request.with(csrf()).contentType("application/json").content(payload));
    }
}
