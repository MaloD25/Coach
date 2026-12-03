package com.malo.coach.calendar;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.calendar.LiveMatchEngine.Event;
import com.malo.coach.calendar.LiveMatchEngine.EventType;
import com.malo.coach.calendar.LiveMatchEngine.Side;
import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;
import com.malo.coach.club.LineupFormation;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@Testcontainers
@Transactional
class RealOpponentSimulationIntegrationTest {
    private static final String EMAIL = "real-match@example.test";
    private static final LocalDate DATE = LocalDate.of(2026, 8, 15);
    private static final double REAL_EFFECTIVE = 911.0 / 11;

    @Container static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private ClubRepository clubs;
    @Autowired private CareerCalendarRepository calendar;
    @Autowired private CareerOpponentRosterService rosters;
    @Autowired private CareerMatchSimulationService simulation;
    @Autowired private LiveMatchSessionService sessions;
    @Autowired private ObjectMapper json;
    @Autowired private EntityManager entities;
    @MockitoSpyBean private MatchScoreSimulator simulator;

    @Test
    void quickLeagueUsesRealAndNeutralEffectiveStrengthsAndCreditsAWinOnlyOnce() {
        var fixture = prepareRound(false);
        doReturn(new MatchScoreSimulator.Score(2, 0)).when(simulator).simulate(anyDouble(), anyDouble(), any(RandomGenerator.class));

        var result = simulation.playMatch(EMAIL, fixture.match());

        assertEquals(2, result.homeGoals());
        verify(simulator).simulate(eq(fixture.ownRating()), eq(REAL_EFFECTIVE), any(RandomGenerator.class));
        verify(simulator).simulate(eq(70.0), eq(74.0), any(RandomGenerator.class));
        assertEquals(450, supporterDelta(fixture.match()));
        assertEquals(result, simulation.playMatch(EMAIL, fixture.match()));
        verify(simulator, times(4)).simulate(anyDouble(), anyDouble(), any(RandomGenerator.class));
        assertEquals(1, count("SELECT count(*) FROM club_supporter_events WHERE fixture_id = ?", fixture.match()));
        assertEquals(1, count("SELECT count(*) FROM club_economy_transactions WHERE source_type = 'MATCH_WIN' AND source_id = ?", fixture.match()));
        assertEquals(22, count("SELECT count(*) FROM career_match_performances WHERE fixture_id = ?", fixture.match()));
    }

    @Test
    void liveKeepsBothCopiesOfACatalogPlayerAndUsesTheSavedRatingAfterSubstitution() {
        var fixture = prepareRound(false);
        var kickoff = sessions.start(EMAIL, fixture.match());
        assertEquals(kickoff, sessions.start(EMAIL, fixture.match()));
        var ownIds = kickoff.home().squad().stream().map(player -> player.id()).toList();
        assertTrue(kickoff.away().squad().stream().noneMatch(player -> ownIds.contains(player.id())));
        assertTrue(ownIds.contains(fixture.sharedCatalogId()));
        var shared = kickoff.away().opponentIdentities().entrySet().stream()
                .filter(entry -> entry.getValue().catalogPlayerId() == fixture.sharedCatalogId()).findFirst().orElseThrow();
        assertEquals(914.0 / 11, kickoff.away().averageOriginalRating());
        assertEquals(85, kickoff.away().effectiveStarters().get(1).rating());
        long striker = kickoff.away().starterIds().get(1);
        assertEquals("AG", kickoff.away().squad().stream().filter(player -> player.id() == striker).findFirst().orElseThrow().position());

        var engine = new LiveMatchEngine();
        var state = engine.start(LiveMatchSessionService.toLineup(kickoff.home()),
                LiveMatchSessionService.toLineup(kickoff.away()), kickoff.endMinute());
        long incoming = kickoff.away().squad().stream().filter(player -> "Réserve".equals(player.name())).findFirst().orElseThrow().id();
        state = LiveMatchSessionService.replacePlayer(engine, kickoff.away(), state, Side.AWAY, striker, incoming);
        assertEquals(70, state.away().starters().stream().filter(player -> player.id() == incoming).findFirst().orElseThrow().rating());
        assertEquals(4, state.substitutionsRemaining(Side.AWAY));
        state = engine.advanceWithCard(state, Side.AWAY, shared.getKey(), EventType.YELLOW_CARD);
        assertEquals(1, state.yellowCardsFor(Side.AWAY, shared.getKey()));
        assertEquals(0, state.yellowCardsFor(Side.HOME, fixture.sharedCatalogId()));
        var events = new ArrayList<>(state.events());
        events.add(new Event(10, Side.HOME, EventType.GOAL, fixture.sharedCatalogId(), null));
        events.add(new Event(20, Side.AWAY, EventType.GOAL, shared.getKey(), null));
        events.add(new Event(88, Side.HOME, EventType.GOAL, fixture.sharedCatalogId(), null));
        var completed = new LiveMatchEngine.State(kickoff.endMinute(), state.home(), state.away(), events, kickoff.endMinute());
        saveProgress(fixture.match(), completed);

        assertTrue(LiveMatchNewsFacts.fromMatch(kickoff, completed).upset());
        var result = sessions.finish(EMAIL, fixture.match());
        assertEquals(2, result.homeGoals());
        assertEquals(1, result.awayGoals());
        assertEquals(450, supporterDelta(fixture.match()));
        assertEquals(result, sessions.finish(EMAIL, fixture.match()));
        verify(simulator, times(3)).simulate(anyDouble(), anyDouble(), any(RandomGenerator.class));
        assertEquals(1, count("SELECT count(*) FROM club_supporter_events WHERE fixture_id = ?", fixture.match()));
        assertEquals(1, count("SELECT count(*) FROM club_economy_transactions WHERE source_type = 'MATCH_WIN' AND source_id = ?", fixture.match()));
        assertEquals(1, count("SELECT count(*) FROM career_match_performances WHERE fixture_id = ? AND team_id = ? AND player_number = ? AND goals = 1",
                fixture.match(), fixture.opponentTeam(), shared.getValue().snapshotPlayerId()));
    }

    @Test
    void realCupUsesForcesAndShootoutsWhilePilotMatchesKeepTheirDraw() {
        var fixture = prepareRound(true);
        doReturn(new MatchScoreSimulator.Score(1, 1)).when(simulator).simulate(anyDouble(), anyDouble(), any(RandomGenerator.class));

        var result = simulation.playMatch(EMAIL, fixture.match());

        assertEquals(1, result.homeGoals());
        assertEquals(1, result.awayGoals());
        assertNotNull(result.homePenalties());
        assertNotEquals(result.homePenalties(), result.awayPenalties());
        verify(simulator).simulate(eq(fixture.ownRating()), eq(REAL_EFFECTIVE), any(RandomGenerator.class));
        verify(simulator).simulate(eq(70.0), eq(74.0), any(RandomGenerator.class));
        verify(simulator, times(2)).simulate(anyDouble(), anyDouble(), any(RandomGenerator.class));
        assertEquals(2, count("SELECT count(*) FROM career_fixtures WHERE competition_id = ? AND round_no = 2", fixture.competition()));
        long expectedWinner = result.homePenalties() > result.awayPenalties() ? fixture.ownTeam() : fixture.opponentTeam();
        assertEquals(expectedWinner, jdbc.queryForObject("""
                SELECT home_team_id FROM career_fixtures WHERE competition_id = ? AND round_no = 2 AND cup_slot = 1
                """, Long.class, fixture.competition()));
        assertEquals(result, simulation.playMatch(EMAIL, fixture.match()));
    }

    @Test
    void finishesALegacySessionFromItsSavedPlayers() {
        var user = users.saveAndFlush(new User("Coach OPP", EMAIL, "hash"));
        var club = clubs.saveAndFlush(new Club(user, "Coach FC", "Stade", "Ville", "France"));
        for (String position : LineupFormation.POSITIONS) {
            long player = insertPlayer(null, position, 78, "Coach " + position);
            jdbc.update("INSERT INTO club_players (club_id,player_id) VALUES (?,?)", club.getId(), player);
        }
        long season = calendar.insertSeason(club.getId(), DATE);
        long own = calendar.insertTeam(season, "Coach FC", true);
        var pilots = PilotOpponentCatalog.names().stream().map(name -> calendar.insertTeam(season, name, false)).toList();
        long competition = calendar.insertCompetition(season, "PILOT_LEAGUE", "Test");
        calendar.insertFixtures(season, competition, DATE, List.of(
                new LeagueScheduleGenerator.Fixture(1, own, pilots.getFirst()),
                new LeagueScheduleGenerator.Fixture(1, pilots.get(1), pilots.get(2)),
                new LeagueScheduleGenerator.Fixture(1, pilots.get(3), pilots.get(4)),
                new LeagueScheduleGenerator.Fixture(1, pilots.get(5), pilots.get(6))));
        long match = calendar.findFirstPlayerMatch(season).orElseThrow().matchId();
        entities.clear();
        var kickoff = sessions.start(EMAIL, match);
        jdbc.update("""
                UPDATE career_live_match_sessions SET kickoff = kickoff - 'endMinute' - 'tacticCode'
                    #- '{home,opponentIdentities}' #- '{away,opponentIdentities}'
                    #- '{home,effectiveStarters}' #- '{away,effectiveStarters}'
                    #- '{home,assignedPositions}' #- '{away,assignedPositions}' WHERE fixture_id = ?
                """, match);

        var restored = sessions.start(EMAIL, match);
        assertEquals(kickoff.away().squad(), restored.away().squad());
        assertTrue(restored.away().opponentIdentities().isEmpty());
        assertEquals(90, restored.endMinute());
        var progress = sessions.advance(EMAIL, match, 90);
        var result = sessions.finish(EMAIL, match);
        assertEquals(progress.homeGoals(), result.homeGoals());
        assertEquals(progress.awayGoals(), result.awayGoals());
    }

    private Round prepareRound(boolean cup) {
        var user = users.saveAndFlush(new User("Coach OPP", EMAIL, "hash"));
        var club = clubs.saveAndFlush(new Club(user, "Coach FC", "Stade", "Ville", "France"));
        long season = calendar.insertSeason(club.getId(), DATE);
        long own = calendar.insertTeam(season, "Coach FC", true);
        long league = jdbc.queryForObject("INSERT INTO leagues (name,country,division_level) VALUES ('Test','France',1) RETURNING id", Long.class);
        long first = insertRealClub(league, "Adversaire réel");
        long second = insertRealClub(league, "Autre club réel");
        long third = insertRealClub(league, "Troisième club réel");
        long shared = 0;
        for (String position : LineupFormation.POSITIONS) {
            long player = insertPlayer(first, position, position.equals("AG") ? 88 : position.equals("BU") ? 40 : 82, position);
            if (position.equals("AG")) {
                shared = player;
            } else {
                player = insertPlayer(null, position, 77, "Coach " + position);
            }
            jdbc.update("INSERT INTO club_players (club_id,player_id) VALUES (?,?)", club.getId(), player);
            insertPlayer(second, position, 70, position);
            insertPlayer(third, position, 74, position);
        }
        long winger = insertPlayer(first, "AG", 88, "Ailier");
        insertPlayer(first, "MOC", 75, "Réserve");
        var real = rosters.createTeams(season, List.of(first, second, third));
        jdbc.update("UPDATE players SET overall_rating = 12 WHERE id = ?", winger);
        var pilots = PilotOpponentCatalog.names().stream().limit(4)
                .map(name -> calendar.insertTeam(season, name, false)).toList();
        long competition = calendar.insertCompetition(season, cup ? "NATIONAL_CUP" : "PILOT_LEAGUE", "Test");
        var pairs = List.of(new LeagueScheduleGenerator.Fixture(1, own, real.getFirst()),
                new LeagueScheduleGenerator.Fixture(1, real.get(1), real.get(2)),
                new LeagueScheduleGenerator.Fixture(1, pilots.get(0), pilots.get(1)),
                new LeagueScheduleGenerator.Fixture(1, pilots.get(2), pilots.get(3)));
        if (cup) {
            for (int index = 0; index < pairs.size(); index++) {
                var pair = pairs.get(index);
                calendar.insertNationalCupFixture(season, competition, 1, index + 1, DATE, pair.homeTeamId(), pair.awayTeamId());
            }
            // Une journée à venir évite de solder immédiatement les tours neutres si le joueur est éliminé.
            long leagueCompetition = calendar.insertCompetition(season, "PILOT_LEAGUE", "Championnat");
            calendar.insertFixtures(season, leagueCompetition, DATE.plusWeeks(1), pairs);
        } else {
            calendar.insertFixtures(season, competition, DATE, pairs);
        }
        long match = calendar.findFirstPlayerMatch(season).orElseThrow().matchId();
        entities.clear();
        return new Round(match, competition, own, real.getFirst(), shared, (10 * 77 + 88) / 11.0);
    }

    private long insertRealClub(long league, String name) {
        return jdbc.queryForObject("INSERT INTO real_clubs (name, league_id) VALUES (?,?) RETURNING id", Long.class, name, league);
    }

    private long insertPlayer(Long club, String position, int rating, String name) {
        return jdbc.queryForObject("""
                INSERT INTO players (real_club_id,position,overall_rating,name) VALUES (?,?,?,?) RETURNING id
                """, Long.class, club, position, rating, name);
    }

    private void saveProgress(long match, LiveMatchEngine.State state) {
        jdbc.update("UPDATE career_live_match_sessions SET progress = CAST(? AS jsonb) WHERE fixture_id = ?",
                json.writeValueAsString(Map.of("seed", 1, "state", state)), match);
    }

    private int supporterDelta(long match) {
        return count("SELECT requested_delta FROM club_supporter_events WHERE fixture_id = ?", match);
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private record Round(long match, long competition, long ownTeam, long opponentTeam, long sharedCatalogId, double ownRating) {
    }
}
