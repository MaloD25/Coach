package com.malo.coach.calendar;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.LinkedHashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {"coach.catalog.import.enabled=false", "coach.catalog.organizations-import.enabled=false",
        "coach.champions-league.enabled=false", "coach.europa-league.enabled=false"})
@Testcontainers
class FullSeasonParticipantsIntegrationTest {

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired private FullSeasonParticipants fullSeasonParticipants;
    @Autowired private CareerSeasonService seasons;
    @Autowired private CareerCalendarRepository calendar;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private ClubRepository clubs;


    @Test
    @Transactional
    void selectsACompleteCatalogWithoutChangingThePlayableSeason() {
        var divisions = List.of(
                new FullDivision("France", "api-football", "61", "1298", 18),
                new FullDivision("Angleterre", "wikidata", "Q9448", "1346", 20),
                new FullDivision("Allemagne", "wikidata", "Q82595", "185", 18),
                new FullDivision("Italy", "api-football", "135", "512", 20),
                new FullDivision("Espagne", "wikidata", "Q324867", "535", 20));
        var leagueIds = new LinkedHashMap<String, Long>();
        var replacedIds = new LinkedHashMap<String, Long>();
        for (var division : divisions) {
            long leagueId = jdbc.queryForObject("""
                    INSERT INTO leagues (name, country, division_level, source, source_league_id)
                    VALUES (?, ?, 1, ?, ?) RETURNING id
                    """, Long.class, "Division " + division.country(), division.country(),
                    division.source(), division.sourceId());
            leagueIds.put(division.country(), leagueId);
            for (int index = 0; index < division.teamCount(); index++) {
                long clubId = insertPlayableClub(leagueId, "Club " + division.country() + " " + index);
                String sourceId = index == 0 ? division.replacementId() : "fixture-" + clubId;
                jdbc.update("UPDATE real_clubs SET source = 'api-football', source_club_id = ? WHERE id = ?",
                        sourceId, clubId);
                if (index == 0) replacedIds.put(division.country(), clubId);
            }
        }

        var selected = fullSeasonParticipants.select("France");
        assertEquals(leagueIds.get("France").longValue(), selected.domesticLeagueId());
        assertEquals(replacedIds.get("France").longValue(), selected.replacedRealClubId());
        assertEquals(18, selected.domesticParticipants().size());
        for (var division : divisions.subList(1, divisions.size())) {
            var foreign = selected.foreignParticipants().get(leagueIds.get(division.country()));
            assertEquals(division.teamCount(), foreign.size());
            assertTrue(foreign.contains(replacedIds.get(division.country())));
        }
        assertEquals(18, jdbc.queryForObject("SELECT count(*) FROM real_clubs WHERE league_id = ?", Integer.class,
                selected.domesticLeagueId()));
        assertEquals(11, jdbc.queryForObject("SELECT count(*) FROM players WHERE real_club_id = ?", Integer.class,
                selected.replacedRealClubId()));

        String email = "coach-full-catalog@example.test";
        var user = users.saveAndFlush(new User("Coach catalogue", email, "hash"));
        clubs.saveAndFlush(new Club(user, "Coach FC", "Stade", "Ville", "France"));
        long seasonId = seasons.initializePilotSeason(email).seasonId();
        assertEquals(7, calendar.findRealOpponentIds(seasonId).size());
        assertEquals(56, seasons.findLeagueMatches(email).size());
    }

    private record FullDivision(String country, String source, String sourceId, String replacementId, int teamCount) {
    }

    private long insertPlayableClub(long leagueId, String name) {
        long clubId = jdbc.queryForObject("INSERT INTO real_clubs (name, league_id) VALUES (?, ?) RETURNING id",
                Long.class, name, leagueId);
        jdbc.update("""
                INSERT INTO players (name, position, overall_rating, real_club_id)
                SELECT 'Joueur ' || number, CASE WHEN number = 1 THEN 'G' ELSE 'DC' END, 70, ?
                FROM generate_series(1, 11) AS player(number)
                """, clubId);
        return clubId;
    }
}
