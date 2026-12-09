package com.malo.coach.calendar;

import com.malo.coach.support.IsolatedPostgres;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.club.ClubService;
import com.malo.coach.club.CreateClubRequest;
import com.malo.coach.club.EuropeanChoice;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"coach.calendar.full-season-adoption=false", "coach.catalog.import.enabled=false",
        "coach.catalog.organizations-import.enabled=false",
        "coach.europa-league.enabled=false"})
@IsolatedPostgres
@AutoConfigureMockMvc
@Transactional
class ChampionsLeagueCareerIntegrationTest {
    private static final String EMAIL = "c1-career@example.test";
    private static final String CODE = ChampionsLeagueCalendarRepository.CODE;


    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private ClubService clubs;
    @Autowired private CareerSeasonService seasons;
    @Autowired private CareerMatchSimulationService simulation;
    @Autowired private LiveMatchSessionService live;
    @Autowired private ObjectMapper json;
    @Autowired private MockMvc mvc;

    @BeforeEach
    void catalog() {
        var historical = InitialEuropeanRankings.load();
        var leagues = java.util.Map.of(
                "France", new InitialEuropeanRankings.Key("api-football", "61"),
                "England", new InitialEuropeanRankings.Key("wikidata", "Q9448"),
                "Germany", new InitialEuropeanRankings.Key("wikidata", "Q82595"),
                "Spain", new InitialEuropeanRankings.Key("wikidata", "Q324867"),
                "Italy", new InitialEuropeanRankings.Key("api-football", "135"));
        for (var entry : new java.util.TreeMap<>(leagues).entrySet()) {
            String country = entry.getKey();
            var key = entry.getValue();
            long league = jdbc.queryForObject("""
                    INSERT INTO leagues (name, country, division_level, source, source_league_id)
                    VALUES (?, ?, 1, ?, ?) RETURNING id
                    """, Long.class, "D1 " + country, country, key.source(), key.id());
            for (int index = 0; index < 7; index++) {
                insertPlayableClub(league, country + " " + index, historical.get(key).get(index));
            }
        }
    }

    private void insertPlayableClub(long league, String name, InitialEuropeanRankings.Key key) {
        long club = jdbc.queryForObject("""
                INSERT INTO real_clubs (name, league_id, source, source_club_id)
                VALUES (?, ?, ?, ?) RETURNING id
                """, Long.class, name, league, key.source(), key.id());
        for (String position : List.of("G", "DG", "DC", "DC", "DD", "MDC", "MC", "MOC", "AG", "AD", "BU")) {
            jdbc.update("""
                    INSERT INTO players (name, position, overall_rating, real_club_id)
                    VALUES (?, ?, 75, ?)
                    """, name + " " + position, position, club);
        }
    }

    @Test
    void selectsTheOfficialOrderAndSkipsMissingClubsAndUnplayableSquads() {
        long domesticLeague = jdbc.queryForObject("SELECT id FROM leagues WHERE name = 'D1 France'", Long.class);
        // Les clubs sans identité externe ne remplacent pas leurs anciens rangs.
        jdbc.update("UPDATE real_clubs SET source = NULL, source_club_id = NULL WHERE name IN ('France 0', 'France 6')");
        jdbc.update("DELETE FROM players WHERE real_club_id = (SELECT id FROM real_clubs WHERE name = 'France 1')");
        insertPlayableClub(domesticLeague, "Nouveau promu", new InitialEuropeanRankings.Key("api-football", "999998"));
        createClub(EMAIL, EuropeanChoice.CHAMPIONS_LEAGUE);
        long seasonId = seasons.initializePilotSeason(EMAIL).seasonId();
        var plan = seasons.findChampionsLeague(EMAIL, seasonId).orElseThrow().plan();
        assertEquals(24, plan.participants().size());
        assertEquals(24, plan.participants().stream().map(ChampionsLeagueCalendarRepository.Participant::teamId).distinct().count());
        assertEquals(1, plan.participants().stream().filter(p -> p.realClubId() == null).count());
        for (String country : List.of("France", "England", "Germany", "Spain", "Italy")) {
            int first = country.equals("France") ? 2 : 0;
            var expected = java.util.stream.IntStream.range(first, 5).mapToObj(index -> country + " " + index).toList();
            var selected = jdbc.queryForList("""
                    SELECT c.name FROM career_competition_participants p
                    JOIN career_teams t ON t.id = p.team_id
                    JOIN real_clubs c ON c.id = t.real_club_id
                    JOIN leagues l ON l.id = p.league_id
                    JOIN career_european_rankings r ON r.season_id = t.season_id
                        AND r.league_id = p.league_id AND r.real_club_id = c.id
                    WHERE p.competition_id = ? AND l.country = ? ORDER BY r.ranking_position
                    """, String.class, plan.competitionId(), country);
            assertEquals(expected, selected);
        }
        assertEquals(plan, seasons.findChampionsLeague(EMAIL, seasonId).orElseThrow().plan());
        String otherEmail = "c1-other@example.test";
        createClub(otherEmail, EuropeanChoice.CHAMPIONS_LEAGUE);
        long otherSeason = seasons.initializePilotSeason(otherEmail).seasonId();
        var otherPlan = seasons.findChampionsLeague(otherEmail, otherSeason).orElseThrow().plan();
        assertEquals(realParticipants(plan), realParticipants(otherPlan));
    }

    private static List<Long> realParticipants(ChampionsLeagueCalendarRepository.Plan plan) {
        return plan.participants().stream().map(ChampionsLeagueCalendarRepository.Participant::realClubId)
                .filter(java.util.Objects::nonNull).sorted().toList();
    }

    @Test
    void refusesToReplaceMissingHistoricalQualifiersWithUnrankedClubs() {
        jdbc.update("""
                UPDATE real_clubs SET source_club_id = 'unranked-' || id
                WHERE name IN ('England 0', 'England 1', 'England 2')
                """);
        createClub(EMAIL, EuropeanChoice.CHAMPIONS_LEAGUE);
        assertTrue(org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> seasons.initializePilotSeason(EMAIL)).getMessage().contains("Classement incomplet"));
    }

    @Test
    void preservesExplicitNonParticipationAndTheFutureEuropaChoice() {
        for (var choice : List.of(EuropeanChoice.NONE, EuropeanChoice.EUROPA_LEAGUE)) {
            String email = choice.name().toLowerCase(java.util.Locale.ROOT) + "@example.test";
            createClub(email, choice);
            seasons.initializePilotSeason(email);
            assertTrue(seasons.findChampionsLeague(email, null).isEmpty());
            assertEquals("PILOT_LEAGUE", seasons.findNextMatch(email).orElseThrow().competitionCode());
        }
    }

    @Test
    void playsACompleteCareerWithLiveAndQuickMatchesAndKeepsTheEuropeanChampion() throws Exception {
        createClub(EMAIL, EuropeanChoice.CHAMPIONS_LEAGUE);
        assertEquals("CHAMPIONS_LEAGUE", jdbc.queryForObject("""
                SELECT c.european_choice FROM clubs c JOIN users u ON u.id = c.user_id WHERE u.email = ?
                """, String.class, EMAIL));
        mvc.perform(get("/api/clubs/me/calendar/features").with(user(EMAIL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.championsLeagueEnabled").value(true))
                .andExpect(jsonPath("$.europaLeagueEnabled").value(false));
        long seasonId = seasons.initializePilotSeason(EMAIL).seasonId();
        var initial = seasons.findChampionsLeague(EMAIL, seasonId).orElseThrow();
        assertEquals(24, initial.table().standings().size());
        assertFalse(initial.table().complete());
        assertTrue(initial.knockout().isEmpty());
        assertEquals(72, initial.results().size());
        mvc.perform(get("/api/clubs/me/calendar/champions-league").with(user(EMAIL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.table.standings.length()").value(24))
                .andExpect(jsonPath("$.results.length()").value(72));
        long competitionId = initial.plan().competitionId();
        int referenceCount = jdbc.queryForObject("SELECT COUNT(*) FROM career_european_rankings WHERE season_id = ?",
                Integer.class, seasonId);
        assertEquals(35, referenceCount);

        LocalDate previous = LocalDate.MIN;
        boolean playedLive = false;
        int europeanMatches = 0;
        for (int guard = 0; guard < 40; guard++) {
            var next = seasons.findNextMatch(EMAIL);
            if (next.isEmpty()) break;
            var match = next.orElseThrow();
            assertTrue(match.scheduledOn().isAfter(previous));
            previous = match.scheduledOn();
            if (CODE.equals(match.competitionCode())) {
                europeanMatches++;
                if (!playedLive) {
                    var kickoff = live.start(EMAIL, match.matchId());
                    assertTrue(live.advance(EMAIL, match.matchId(), kickoff.endMinute()).finished());
                    var result = live.finish(EMAIL, match.matchId());
                    assertEquals(result, live.finish(EMAIL, match.matchId()));
                    playedLive = true;
                    continue;
                }
            }
            var result = simulation.playMatch(EMAIL, match.matchId());
            assertEquals(result, simulation.playMatch(EMAIL, match.matchId()));
        }
        assertTrue(playedLive);
        assertTrue(europeanMatches >= 6);
        assertTrue(seasons.findNextMatch(EMAIL).isEmpty());
        var completed = seasons.findChampionsLeague(EMAIL, seasonId).orElseThrow();
        assertEquals(101, completed.results().size());
        assertTrue(completed.results().stream().allMatch(ChampionsLeagueCalendarRepository.PlayedFixture::played));
        assertEquals(16, completed.table().qualified().size());
        assertTrue(completed.knockout().orElseThrow().champion().isPresent());
        mvc.perform(get("/api/clubs/me/calendar/champions-league").param("seasonId", Long.toString(seasonId))
                        .with(user(EMAIL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.knockout.champion.teamId").isNumber());
        assertEquals(completed, seasons.findChampionsLeague(EMAIL, seasonId).orElseThrow());
        assertEquals(competitionId, completed.plan().competitionId());
        assertTrue(seasons.findPilotSeason(EMAIL).orElseThrow().completed());
        assertEquals(europeanMatches, jdbc.queryForObject("""
                SELECT count(*) FROM club_supporter_events e
                JOIN career_fixtures f ON f.id = e.fixture_id WHERE f.competition_id = ?
                """, Integer.class, competitionId));

        boolean qualified = seasons.findPilotLeagueStandings(EMAIL).stream().filter(CareerLeagueStanding::playerControlled)
                .findFirst().orElseThrow().position() <= 4;
        long nextSeason = seasons.startNextSeason(EMAIL).seasonId();
        assertEquals(qualified, seasons.findChampionsLeague(EMAIL, nextSeason).orElseThrow().teams().stream()
                .anyMatch(ChampionsLeaguePhaseService.Team::playerControlled));
        assertEquals(completed, seasons.findChampionsLeague(EMAIL, seasonId).orElseThrow());
    }

    @Test
    void continuesToTheFinalAfterThePlayerIsEliminatedFromTheLeaguePhase() {
        createClub(EMAIL, EuropeanChoice.CHAMPIONS_LEAGUE);
        long seasonId = seasons.initializePilotSeason(EMAIL).seasonId();
        long competition = seasons.findChampionsLeague(EMAIL, seasonId).orElseThrow().plan().competitionId();
        long playerTeam = jdbc.queryForObject("SELECT id FROM career_teams WHERE season_id = ? AND player_controlled",
                Long.class, seasonId);
        jdbc.update("""
                UPDATE career_fixtures
                SET home_goals = CASE WHEN home_team_id = ? THEN 0 ELSE 1 END,
                    away_goals = CASE WHEN away_team_id = ? THEN 0 ELSE 1 END
                WHERE competition_id = ? AND round_no < 6
                """, playerTeam, playerTeam, competition);
        playUntilRound(6);
        simulation.playMatch(EMAIL, seasons.findNextMatch(EMAIL).orElseThrow().matchId());
        assertTrue(seasons.findChampionsLeague(EMAIL, seasonId).orElseThrow().table().eliminated().stream()
                .anyMatch(CareerLeagueStanding::playerControlled));
        for (int attempt = 0; attempt < 20; attempt++) {
            var next = seasons.findNextMatch(EMAIL);
            if (next.isEmpty()) break;
            assertNotEquals(CODE, next.orElseThrow().competitionCode());
            simulation.playMatch(EMAIL, next.orElseThrow().matchId());
        }
        assertTrue(seasons.findPilotSeason(EMAIL).orElseThrow().completed());
        assertTrue(seasons.findChampionsLeague(EMAIL, seasonId).orElseThrow().knockout().orElseThrow()
                .champion().isPresent());
    }

    @Test
    void savesAndResumesExtraTimeWhenTheReturnLegHasAWinnerButTheAggregateIsTied() {
        createClub(EMAIL, EuropeanChoice.CHAMPIONS_LEAGUE);
        long seasonId = seasons.initializePilotSeason(EMAIL).seasonId();
        long competition = seasons.findChampionsLeague(EMAIL, seasonId).orElseThrow().plan().competitionId();
        long playerTeam = jdbc.queryForObject("SELECT id FROM career_teams WHERE season_id = ? AND player_controlled",
                Long.class, seasonId);
        // Fixer les résultats des cinq premières journées pour garantir une équipe utilisateur qualifiée.
        jdbc.update("""
                UPDATE career_fixtures
                SET home_goals = CASE WHEN home_team_id = ? THEN 5 WHEN away_team_id = ? THEN 0 ELSE 1 END,
                    away_goals = CASE WHEN away_team_id = ? THEN 5 WHEN home_team_id = ? THEN 0 ELSE 1 END
                WHERE competition_id = ? AND round_no < 6
                """, playerTeam, playerTeam, playerTeam, playerTeam, competition);
        playUntilRound(6);
        simulation.playMatch(EMAIL, seasons.findNextMatch(EMAIL).orElseThrow().matchId());
        var firstLeg = playerFixture(seasonId, 7, playerTeam);
        // Le club utilisateur reçoit au retour si son classement est meilleur que celui de son adversaire.
        assertEquals(playerTeam, playerFixture(seasonId, 8, playerTeam).home());
        playUntilRound(7);
        jdbc.update("UPDATE career_fixtures SET home_goals = 1, away_goals = 0 WHERE id = ?", firstLeg.id());
        playUntilRound(8);

        long matchId = seasons.findNextMatch(EMAIL).orElseThrow().matchId();
        var kickoff = live.start(EMAIL, matchId);
        int regulationEnd = kickoff.endMinute();
        var home = LiveMatchSessionService.toLineup(kickoff.home());
        var away = LiveMatchSessionService.toLineup(kickoff.away());
        var events = new ArrayList<LiveMatchEngine.Event>();
        events.add(new LiveMatchEngine.Event(20, LiveMatchEngine.Side.HOME, LiveMatchEngine.EventType.GOAL,
                home.starters().getFirst().id(), null));
        long seed = 0;
        long minuteStep = 0x9E3779B97F4A7C15L;
        while (true) {
            double roll = new SplittableRandom(seed ^ (minuteStep * regulationEnd)).nextDouble();
            if (roll > 0.6 && roll < 0.7) break;
            seed++;
        }
        jdbc.update("UPDATE career_live_match_sessions SET progress = CAST(? AS jsonb) WHERE fixture_id = ?",
                json.writeValueAsString(Map.of("seed", seed, "state",
                        new LiveMatchEngine.State(regulationEnd - 1, home, away, events, regulationEnd))), matchId);

        var atRegulation = live.advance(EMAIL, matchId, regulationEnd);
        assertEquals(1, atRegulation.homeGoals());
        assertEquals(0, atRegulation.awayGoals());
        assertFalse(atRegulation.finished());
        assertEquals(regulationEnd + 30, atRegulation.endMinute());
        var half = live.advance(EMAIL, matchId, regulationEnd + 15);
        assertFalse(half.finished());
        assertEquals(half, live.getProgress(EMAIL, matchId));
        int extraEnd = regulationEnd + 30;
        long extraSeed = 0;
        while (true) {
            double roll = new SplittableRandom(extraSeed ^ (minuteStep * extraEnd)).nextDouble();
            if (roll > 0.6 && roll < 0.7) break;
            extraSeed++;
        }
        jdbc.update("UPDATE career_live_match_sessions SET progress = CAST(? AS jsonb) WHERE fixture_id = ?",
                json.writeValueAsString(Map.of("seed", extraSeed, "state",
                        new LiveMatchEngine.State(extraEnd - 1, home, away, events, extraEnd))), matchId);
        var ended = live.advance(EMAIL, matchId, extraEnd);
        assertEquals(LiveMatchSessionService.Phase.SHOOTOUT, ended.phase());
        assertEquals(1, ended.homeGoals());
        assertEquals(0, ended.awayGoals());
        assertFalse(ended.finished());
        assertEquals(ended, live.getProgress(EMAIL, matchId));
        var target = AopTestUtils.getUltimateTargetObject(live);
        var original = ReflectionTestUtils.getField(target, "shootoutRandom");
        var draws = mock(java.util.random.RandomGenerator.class);
        when(draws.nextDouble()).thenReturn(0.0, .99, 0.0, .99, 0.0, .99);
        ReflectionTestUtils.setField(target, "shootoutRandom", draws);
        try {
            for (int index = 0; index < 6; index++) live.playKick(EMAIL, matchId, index, InteractiveShootout.Direction.CENTER);
        } finally {
            ReflectionTestUtils.setField(target, "shootoutRandom", original);
        }
        var result = live.finish(EMAIL, matchId);
        var stored = playerFixture(seasonId, 8, playerTeam);
        assertNotNull(stored.homeExtra());
        assertEquals(1 + stored.homeExtra(), result.homeGoals());
        assertEquals(stored.awayExtra().intValue(), result.awayGoals());
        assertEquals(3, result.homePenalties());
        assertEquals(0, result.awayPenalties());
        assertEquals(result, live.finish(EMAIL, matchId));
    }

    private ChampionsLeagueCalendarRepository.PlayedFixture playerFixture(long seasonId, int round, long playerTeam) {
        return seasons.findChampionsLeague(EMAIL, seasonId).orElseThrow().results().stream()
                .filter(fixture -> fixture.round() == round && (fixture.home() == playerTeam || fixture.away() == playerTeam))
                .findFirst().orElseThrow();
    }

    private void playUntilRound(int round) {
        for (int attempt = 0; attempt < 30; attempt++) {
            var next = seasons.findNextMatch(EMAIL).orElseThrow();
            if (CODE.equals(next.competitionCode()) && next.round() == round) return;
            simulation.playMatch(EMAIL, next.matchId());
        }
        fail("Journée européenne introuvable : " + round);
    }

    private void createClub(String email, EuropeanChoice choice) {
        users.saveAndFlush(new User(email.substring(0, email.indexOf('@')), email, "hash"));
        clubs.createClub(email, new CreateClubRequest("Club C1", "Stade", "Ville", "France", null, "lion",
                "classique", "#112233", "#334455", "#556677", choice));
    }
}
