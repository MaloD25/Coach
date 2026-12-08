package com.malo.coach.auth;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class ProfileService {

    private static final String ACCOUNT_CONDITION = " WHERE id = :id AND session_version = :version";
    private static final String CAREER_CONSTRAINTS = """
            SET CONSTRAINTS fk_career_fixture_home_team, fk_career_fixture_away_team,
                fk_career_full_cup_format, fk_career_full_cup_date, fk_career_team_opponent_season,
                fk_career_team_opponent_roster, career_match_performances_team_id_fkey,
                career_player_awards_season_id_winner_team_id_fkey, career_national_cup_seeds_season_id_team_id_fkey
            """;
    private final JdbcClient jdbc;
    private final PasswordEncoder passwords;

    ProfileService(JdbcClient jdbc, PasswordEncoder passwords) {
        this.jdbc = jdbc;
        this.passwords = passwords;
    }

    Account account(SessionAccount owner) {
        return forAccount("SELECT username, email, created_at FROM users" + ACCOUNT_CONDITION, owner)
                .query((row, index) -> new Account(row.getString("username"), row.getString("email"),
                        row.getObject("created_at", OffsetDateTime.class)))
                .optional().orElseThrow(ProfileService::revoked);
    }

    @Transactional
    Account rename(SessionAccount owner, String username) {
        String normalized = username.trim();
        if (normalized.length() < RegisterRequest.USERNAME_MIN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le pseudo doit contenir entre 3 et 50 caractères");
        }
        try {
            requireUpdated(forAccount("UPDATE users SET username = :username" + ACCOUNT_CONDITION, owner)
                    .param("username", normalized).update());
        } catch (DuplicateKeyException exception) {
            throw new IllegalArgumentException("Ce pseudo est déjà utilisé", exception);
        }
        return account(owner);
    }

    @Transactional
    void changePassword(SessionAccount owner, String current, String replacement) {
        verifyPassword(owner, current);
        if (tooLong(replacement)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le mot de passe dépasse 72 octets UTF-8.");
        }
        requireUpdated(forAccount("""
                UPDATE users SET password_hash = :hash, session_version = session_version + 1
                """ + ACCOUNT_CONDITION, owner).param("hash", passwords.encode(replacement)).update());
    }

    @Transactional
    void delete(SessionAccount owner, String current) {
        if (owner == null) throw revoked();
        // Join existing game writes on the club lock before locking the owner.
        jdbc.sql("SELECT id FROM clubs WHERE user_id = :id FOR UPDATE")
                .param("id", owner.id()).query(Long.class).optional();
        verifyPassword(owner, current);
        jdbc.sql(CAREER_CONSTRAINTS + "DEFERRED").update();
        requireUpdated(forAccount("DELETE FROM users" + ACCOUNT_CONDITION, owner).update());
        jdbc.sql(CAREER_CONSTRAINTS + "IMMEDIATE").update();
    }

    Preferences preferences(SessionAccount owner) {
        return forAccount("""
                SELECT match_speed, ballon_or_animation, reduced_motion, confirm_quick_simulation, pack_notifications
                FROM users
                """ + ACCOUNT_CONDITION, owner)
                .query((row, index) -> new Preferences(row.getInt("match_speed"), row.getBoolean("ballon_or_animation"),
                        row.getBoolean("reduced_motion"), row.getBoolean("confirm_quick_simulation"),
                        row.getBoolean("pack_notifications")))
                .optional().orElseThrow(ProfileService::revoked);
    }

    @Transactional
    Preferences updatePreferences(SessionAccount owner, Preferences preferences) {
        requireUpdated(forAccount("""
                UPDATE users SET match_speed = :speed, ballon_or_animation = :ceremony, reduced_motion = :motion,
                                 confirm_quick_simulation = :confirmation, pack_notifications = :notifications
                """ + ACCOUNT_CONDITION, owner)
                .param("speed", preferences.matchSpeed()).param("ceremony", preferences.ballonOrAnimation())
                .param("motion", preferences.reducedMotion()).param("confirmation", preferences.confirmQuickSimulation())
                .param("notifications", preferences.packNotifications()).update());
        return preferences;
    }

    private void verifyPassword(SessionAccount owner, String current) {
        String hash = forAccount("SELECT password_hash FROM users" + ACCOUNT_CONDITION + " FOR UPDATE", owner)
                .query(String.class).optional().orElseThrow(ProfileService::revoked);
        if (tooLong(current) || !passwords.matches(current, hash)) {
            throw new InvalidCredentialsException();
        }
    }

    private JdbcClient.StatementSpec forAccount(String sql, SessionAccount owner) {
        if (owner == null) throw revoked();
        return jdbc.sql(sql).param("id", owner.id()).param("version", owner.version());
    }

    private static boolean tooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > 72;
    }

    private static void requireUpdated(int count) {
        if (count != 1) throw revoked();
    }

    private static ResponseStatusException revoked() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Session expirée.");
    }

    record Account(String username, String email, OffsetDateTime createdAt) {}

    record Preferences(int matchSpeed, boolean ballonOrAnimation, boolean reducedMotion,
            boolean confirmQuickSimulation, boolean packNotifications) {}
}
