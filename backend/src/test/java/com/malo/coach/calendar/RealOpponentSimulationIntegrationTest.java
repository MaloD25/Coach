package com.malo.coach.calendar;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.calendar.LiveMatchEngine.Event;
import com.malo.coach.calendar.LiveMatchEngine.EventType;
import com.malo.coach.calendar.LiveMatchEngine.Side;
import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;
import com.malo.coach.club.LineupFormation;
import com.malo.coach.news.ClubNewsRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RealOpponentSimulationIntegrationTest {
    private static final String EMAIL = "real-match@example.test";
    private static final LocalDate DATE = LocalDate.of(2026, 8, 15);
    private static final double REAL_EFFECTIVE = 911.0 / 11;

    @Container static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @TempDir
    static Path logoDirectory;

    @DynamicPropertySource
    static void configureTestProperties(DynamicPropertyRegistry registry) throws IOException {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        String logoPath = logoDirectory.toRealPath().toString();
        registry.add("coach.club-logos.directory", () -> logoPath);
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private ClubRepository clubs;
    @Autowired private CareerCalendarRepository calendar;
    @Autowired private CareerOpponentRosterService rosters;
    @Autowired private CareerAwardRepository awards;
    @Autowired private CareerCompetitionJournal journal;
    @Autowired private CareerMatchPerformanceRepository performances;
    @Autowired private CareerPlayerMatchStatsRepository userStats;
    @Autowired private ClubHistoryRepository history;
    @Autowired private CareerMatchSimulationService simulation;
    @Autowired private LiveMatchSessionService sessions;
    @Autowired private ObjectMapper json;
    @Autowired private EntityManager entities;
    @Autowired private MockMvc mvc;
    @Autowired private ClubNewsRepository news;
    @MockitoSpyBean private MatchScoreSimulator simulator;

    @Test
    void exposesLogoIdentityForCardsCalendarCupDirectResultsAndNews() throws Exception {
        var fixture = prepareRound(true);
        jdbc.update("UPDATE real_clubs SET source = 'wikidata', source_club_id = 'Q8682' WHERE id = ?",
                fixture.opponentRealClub());
        var login = user(EMAIL);
        String calendarApi = "/api/clubs/me/calendar";
        mvc.perform(get("/api/players/" + fixture.sharedCatalogId()).with(login))
                .andExpect(status().isOk()).andExpect(jsonPath("$.clubLogoId").value(541));
        mvc.perform(get("/api/clubs/me/squad").with(login))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + fixture.sharedCatalogId() + ")].clubLogoId",
                        org.hamcrest.Matchers.contains(541)));
        mvc.perform(get("/api/clubs/me").with(login))
                .andExpect(status().isOk()).andExpect(jsonPath("$.logoId").value("lion"));
        mvc.perform(get(calendarApi + "/next-match").with(login))
                .andExpect(status().isOk()).andExpect(jsonPath("$.awayClubLogoId").value(541))
                .andExpect(jsonPath("$.homeClubLogoId").doesNotExist());
        mvc.perform(get(calendarApi + "/matches?month=2026-08").with(login))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].awayClubLogoId").value(541));
        mvc.perform(get(calendarApi + "/standings").with(login))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.clubLogoId == 541)]").isNotEmpty());
        mvc.perform(get(calendarApi + "/national-cup").with(login))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].awayClubLogoId").value(541))
                .andExpect(jsonPath("$[0].playerAtHome").value(true))
                .andExpect(jsonPath("$[3].playerAtHome").value(false))
                .andExpect(jsonPath("$[3].playerAtAway").value(false))
                .andExpect(jsonPath("$[3].awayClubLogoId").doesNotExist());
        calendar.insertNationalCupFixture(fixture.season(), fixture.competition(), 2, 1, DATE.plusWeeks(2),
                fixture.opponentTeam(), fixture.ownTeam());
        mvc.perform(get(calendarApi + "/national-cup").with(login))
                .andExpect(status().isOk()).andExpect(jsonPath("$[4].playerAtAway").value(true))
                .andExpect(jsonPath("$[4].homeClubLogoId").value(541));
        mvc.perform(get("/api/club-logos/541.png")).andExpect(status().isForbidden());
        mvc.perform(get("/api/club-logos/541.png").with(login)).andExpect(status().isNotFound());
        Path installedLogo = logoDirectory.resolve("489.png");
        assertTrue(ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB), "png",
                installedLogo.toFile()));
        mvc.perform(get("/api/club-logos/489.png").with(login))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(Files.readAllBytes(installedLogo)));

        var kickoff = sessions.start(EMAIL, fixture.match());
        assertEquals(541L, kickoff.fixture().awayClubLogoId());
        assertEquals(541L, kickoff.home().squad().stream().filter(p -> p.id() == fixture.sharedCatalogId())
                .findFirst().orElseThrow().clubLogoId());
        assertTrue(kickoff.away().squad().stream().allMatch(p -> Long.valueOf(541).equals(p.clubLogoId())));
        // Simulate a kickoff saved before the logo fields existed.
        jdbc.update("""
                UPDATE career_live_match_sessions
                SET kickoff = kickoff #- '{fixture,awayClubLogoId}' WHERE fixture_id = ?
                """, fixture.match());
        assertEquals(541L, sessions.start(EMAIL, fixture.match()).fixture().awayClubLogoId());

        news.insert(fixture.club(), new ClubNewsRepository.NewArticle("match:" + fixture.match() + ":test",
                DATE, ClubNewsRepository.Category.MATCH, "Match", "Test", null));
        long awayFixture = calendar.findNationalCupMatches(fixture.season()).getLast().matchId();
        news.insert(fixture.club(), new ClubNewsRepository.NewArticle("match:" + awayFixture + ":test",
                DATE, ClubNewsRepository.Category.MATCH, "Déplacement", "Test", null));
        news.insert(fixture.club(), new ClubNewsRepository.NewArticle("legacy:test",
                DATE, ClubNewsRepository.Category.MATCH, "Archive", "Test", null));
        var articles = news.findPage(fixture.club(), 10, 0);
        var homeArticle = articles.stream().filter(article -> article.title().equals("Match")).findFirst().orElseThrow();
        var awayArticle = articles.stream().filter(article -> article.title().equals("Déplacement")).findFirst().orElseThrow();
        var archive = articles.stream().filter(article -> article.title().equals("Archive")).findFirst().orElseThrow();
        assertEquals(541L, homeArticle.awayClubLogoId());
        assertEquals(Boolean.TRUE, homeArticle.playerAtHome());
        assertEquals(541L, awayArticle.homeClubLogoId());
        assertEquals(Boolean.FALSE, awayArticle.playerAtHome());
        assertNull(archive.awayClubLogoId());
        assertNull(archive.playerAtHome());

        calendar.insertNationalCupFixture(fixture.season(), fixture.competition(), 3, 1, DATE.plusWeeks(3),
                fixture.ownTeam(), fixture.opponentTeam());
        jdbc.update("""
                UPDATE career_fixtures SET home_goals = 0,
                    away_goals = CASE WHEN away_team_id = ? THEN 9 ELSE 1 END
                WHERE season_id = ?
                """, fixture.opponentTeam(), fixture.season());
        mvc.perform(get(calendarApi + "/seasons/" + fixture.season() + "/report").with(login))
                .andExpect(status().isOk()).andExpect(jsonPath("$.leagueWinnerClubLogoId").value(541))
                .andExpect(jsonPath("$.cup.winnerClubLogoId").value(541));
    }

    @Test
    void quickLeagueUsesRealAndNeutralEffectiveStrengthsAndCreditsAWinOnlyOnce() {
        var fixture = prepareRound(false);
        jdbc.update("UPDATE real_clubs SET source = 'api-football', source_club_id = '489' WHERE id = ?",
                fixture.opponentRealClub());
        doReturn(new MatchScoreSimulator.Score(2, 0)).when(simulator).simulate(anyDouble(), anyDouble(), any(RandomGenerator.class));

        var result = simulation.playMatch(EMAIL, fixture.match());

        assertEquals(2, result.homeGoals());
        assertEquals(489L, result.awayClubLogoId());
        assertNull(result.homeClubLogoId());
        verify(simulator).simulate(eq(fixture.ownRating()), eq(REAL_EFFECTIVE), any(RandomGenerator.class));
        verify(simulator).simulate(eq(70.0), eq(74.0), any(RandomGenerator.class));
        assertEquals(450, supporterDelta(fixture.match()));
        assertEquals(result, simulation.playMatch(EMAIL, fixture.match()));
        verify(simulator, times(4)).simulate(anyDouble(), anyDouble(), any(RandomGenerator.class));
        assertEquals(1, count("SELECT count(*) FROM club_supporter_events WHERE fixture_id = ?", fixture.match()));
        assertEquals(1, count("SELECT count(*) FROM club_economy_transactions WHERE source_type = 'MATCH_WIN' AND source_id = ?", fixture.match()));
        assertEquals(22, count("SELECT count(*) FROM career_match_performances WHERE fixture_id = ?", fixture.match()));
        assertEquals(22, count("""
                SELECT count(*) FROM career_match_performances WHERE fixture_id = ? AND minutes = 90 AND saves IS NULL
                """, fixture.match()));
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
        var home = LiveMatchSessionService.toLineup(kickoff.home());
        var away = LiveMatchSessionService.toLineup(kickoff.away());
        var state = new LiveMatchEngine.State(30, home, away, List.of(
                new Event(10, Side.HOME, EventType.GOAL, fixture.sharedCatalogId(), null),
                new Event(15, Side.HOME, EventType.SAVE, home.goalkeeperId(), null),
                new Event(20, Side.AWAY, EventType.GOAL, shared.getKey(), null),
                new Event(25, Side.AWAY, EventType.SAVE, away.goalkeeperId(), null)), kickoff.endMinute());
        long incoming = kickoff.away().squad().stream().filter(player -> "Réserve".equals(player.name())).findFirst().orElseThrow().id();
        state = LiveMatchSessionService.replacePlayer(engine, kickoff.away(), state, Side.AWAY, striker, incoming);
        assertEquals(70, state.away().starters().stream().filter(player -> player.id() == incoming).findFirst().orElseThrow().rating());
        assertEquals(4, state.substitutionsRemaining(Side.AWAY));
        state = engine.advanceWithCard(state, Side.AWAY, shared.getKey(), EventType.YELLOW_CARD);
        assertEquals(1, state.yellowCardsFor(Side.AWAY, shared.getKey()));
        assertEquals(0, state.yellowCardsFor(Side.HOME, fixture.sharedCatalogId()));
        var events = new ArrayList<>(state.events());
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
        assertEquals(2, count("SELECT goals FROM career_match_performances WHERE fixture_id = ? AND team_id = ? AND player_number = ?",
                fixture.match(), fixture.ownTeam(), fixture.sharedCatalogId()));
        assertEquals(30, minutes(fixture, kickoff.away().opponentIdentities().get(striker).snapshotPlayerId()));
        assertEquals(kickoff.endMinute() - 30, minutes(fixture, kickoff.away().opponentIdentities().get(incoming).snapshotPlayerId()));
        assertEquals(1, count("SELECT saves FROM career_match_performances WHERE fixture_id = ? AND team_id = ? AND player_number = ?",
                fixture.match(), fixture.ownTeam(), home.goalkeeperId()));
        assertEquals(1, count("SELECT saves FROM career_match_performances WHERE fixture_id = ? AND team_id = ? AND player_number = ?",
                fixture.match(), fixture.opponentTeam(), kickoff.away().opponentIdentities().get(away.goalkeeperId()).snapshotPlayerId()));
        assertEquals(22 + 1, count("SELECT count(*) FROM career_match_performances WHERE fixture_id = ?", fixture.match()));
    }

    @Test
    void ranksRealPlayersSeparatelyByTeamAndSeasonAndKeepsAwardsAfterReplay() {
        var fixture = prepareRound(false);
        doReturn(new MatchScoreSimulator.Score(0, 0)).when(simulator).simulate(anyDouble(), anyDouble(), any(RandomGenerator.class));
        var firstRound = calendar.findRoundMatches(fixture.season(), fixture.competition(), 1);
        calendar.insertFixtures(fixture.season(), fixture.competition(), DATE, firstRound.stream()
                .map(match -> new LeagueScheduleGenerator.Fixture(2, match.homeTeamId(), match.awayTeamId())).toList());
        long cup = calendar.insertCompetition(fixture.season(), "NATIONAL_CUP", "Coupe nationale");
        calendar.insertNationalCupFixture(fixture.season(), cup, 3, 1, DATE.plusWeeks(3), fixture.ownTeam(), fixture.opponentTeam());
        long rivalNumber = playLive(fixture.match(), fixture.sharedCatalogId(), 1, 3);
        long nextMatch = calendar.findFirstPlayerMatch(fixture.season()).orElseThrow().matchId();
        assertEquals(rivalNumber, playLive(nextMatch, fixture.sharedCatalogId(), 1, 2));
        long finalMatch = calendar.findFirstPlayerMatch(fixture.season()).orElseThrow().matchId();
        assertEquals(rivalNumber, playLive(finalMatch, fixture.sharedCatalogId(), 0, 3));
        journal.publishBallonOr(fixture.club(), fixture.season(), DATE, DATE.plusYears(1));

        var rankings = awards.rankings(fixture.season(), fixture.competition(), DATE, DATE.plusYears(1),
                null, null, false, 1, 0, true);
        assertEquals(List.of(fixture.opponentTeam(), fixture.ownTeam()), rankings.stream().map(CareerAwardRepository.Candidate::teamId).toList());
        assertEquals(List.of(rivalNumber, fixture.sharedCatalogId()), rankings.stream().map(CareerAwardRepository.Candidate::number).toList());
        assertEquals(List.of(5, 2), rankings.stream().map(CareerAwardRepository.Candidate::goals).toList());
        assertEquals(List.of(2, 2), rankings.stream().map(CareerAwardRepository.Candidate::appearances).toList());
        var granted = seasonAwards(fixture.season());
        assertEquals(List.of("ballon-or", "month", "player-of-season", "top-scorer"),
                granted.stream().map(row -> row.get("distinction")).toList());
        for (var winner : granted) {
            assertEquals(fixture.opponentTeam(), winner.get("winner_team_id"));
            assertEquals(rivalNumber, winner.get("winner_player_number"));
            assertEquals("AG", winner.get("winner_name"));
            assertEquals("Adversaire réel", winner.get("winner_team"));
        }
        assertEquals(4, count("""
                SELECT count(*) FROM club_news WHERE club_id = ? AND event_key LIKE ? AND category = 'AWARD'
                    AND title LIKE '%AG%' AND description LIKE '%Adversaire réel%'
                """, fixture.club(), "season:" + fixture.season() + ":%"));
        assertEquals(1, count("""
                SELECT count(*) FROM club_news WHERE club_id = ? AND event_key = ?
                    AND title LIKE '%AG%' AND description LIKE '%Adversaire réel%'
                """, fixture.club(), "match:" + fixture.match() + ":rival-headline"));

        long secondSeason = calendar.insertSeason(fixture.club(), DATE.plusYears(1));
        long secondOwn = calendar.insertTeam(secondSeason, "Coach FC", true);
        long secondRival = rosters.createTeams(secondSeason, List.of(fixture.opponentRealClub())).getFirst();
        var pilots = PilotOpponentCatalog.names().stream().limit(6)
                .map(name -> calendar.insertTeam(secondSeason, name, false)).toList();
        long secondLeague = calendar.insertCompetition(secondSeason, "PILOT_LEAGUE", "Championnat");
        calendar.insertFixtures(secondSeason, secondLeague, DATE.plusYears(1), List.of(
                new LeagueScheduleGenerator.Fixture(1, secondOwn, secondRival),
                new LeagueScheduleGenerator.Fixture(1, pilots.get(0), pilots.get(1)),
                new LeagueScheduleGenerator.Fixture(1, pilots.get(2), pilots.get(3)),
                new LeagueScheduleGenerator.Fixture(1, pilots.get(4), pilots.get(5))));
        long secondSeasonMatch = calendar.findFirstPlayerMatch(secondSeason).orElseThrow().matchId();
        assertEquals(rivalNumber, playLive(secondSeasonMatch, fixture.sharedCatalogId(), 1, 2));
        var nextRanking = awards.rankings(secondSeason, secondLeague, DATE.plusYears(1), DATE.plusYears(2),
                null, null, false, 1, 0, true);
        assertEquals(List.of(secondRival, secondOwn), nextRanking.stream().map(CareerAwardRepository.Candidate::teamId).toList());
        assertEquals(List.of(2, 1), nextRanking.stream().map(CareerAwardRepository.Candidate::goals).toList());
        assertEquals(2, userStats.findSeasonTopScorers(fixture.season()).getFirst().goals());
        assertEquals(1, userStats.findSeasonTopScorers(secondSeason).getFirst().goals());
        assertEquals(3L, history.findHistoricalScorers(fixture.club()).getFirst().goals());

        sessions.finish(EMAIL, fixture.match());
        journal.afterLeagueRound(performances.findMatch(nextMatch));
        journal.publishBallonOr(fixture.club(), fixture.season(), DATE, DATE.plusYears(1));
        assertEquals(granted, seasonAwards(fixture.season()));
        assertEquals(22, count("SELECT count(*) FROM career_match_performances WHERE fixture_id = ?", fixture.match()));
        assertEquals(4, count("""
                SELECT count(*) FROM club_news WHERE club_id = ? AND (event_key LIKE ? OR event_key LIKE ?)
                    AND category = 'AWARD'
                """, fixture.club(), "season:" + fixture.season() + ":PILOT_LEAGUE:%",
                "season:" + fixture.season() + ":ALL:%"));

        jdbc.update("DELETE FROM club_lineup_slots WHERE club_id = ? AND player_id = ?",
                fixture.club(), fixture.sharedCatalogId());
        assertEquals(1, jdbc.update("DELETE FROM club_players WHERE club_id = ? AND player_id = ?",
                fixture.club(), fixture.sharedCatalogId()));
        var scorers = performances.findScorers(fixture.club(), fixture.season(), "PILOT_LEAGUE")
                .orElseThrow().scorers();
        assertEquals(List.of(fixture.opponentTeam(), fixture.ownTeam()),
                scorers.stream().map(CompetitionScorers.Entry::teamId).toList());
        assertEquals(List.of(rivalNumber, fixture.sharedCatalogId()),
                scorers.stream().map(CompetitionScorers.Entry::playerNumber).toList());
        assertEquals(List.of(fixture.sharedCatalogId(), fixture.sharedCatalogId()),
                scorers.stream().map(CompetitionScorers.Entry::catalogPlayerId).toList());
        assertEquals(List.of(5L, 2L), scorers.stream().map(CompetitionScorers.Entry::goals).toList());
    }

    private List<Map<String, Object>> seasonAwards(long season) {
        return jdbc.queryForList("""
                SELECT distinction, winner_team_id, winner_player_number, winner_name, winner_team, goals, points
                FROM career_player_awards WHERE season_id = ? ORDER BY distinction, period_start
                """, season);
    }

    private long playLive(long fixture, long catalogId, int homeGoals, int awayGoals) {
        var kickoff = sessions.start(EMAIL, fixture);
        var rival = kickoff.away().opponentIdentities().entrySet().stream()
                .filter(entry -> entry.getValue().catalogPlayerId() == catalogId).findFirst().orElseThrow();
        var events = new ArrayList<Event>();
        for (int goal = 0; goal < homeGoals; goal++) {
            events.add(new Event(10 + goal, Side.HOME, EventType.GOAL, catalogId, null));
        }
        for (int goal = 0; goal < awayGoals; goal++) {
            events.add(new Event(20 + goal, Side.AWAY, EventType.GOAL, rival.getKey(), null));
        }
        saveProgress(fixture, new LiveMatchEngine.State(kickoff.endMinute(), LiveMatchSessionService.toLineup(kickoff.home()),
                LiveMatchSessionService.toLineup(kickoff.away()), events, kickoff.endMinute()));
        sessions.finish(EMAIL, fixture);
        return rival.getValue().snapshotPlayerId();
    }

    private int minutes(Round fixture, long snapshotId) {
        return count("SELECT minutes FROM career_match_performances WHERE fixture_id = ? AND team_id = ? AND player_number = ?",
                fixture.match(), fixture.opponentTeam(), snapshotId);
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
        var club = new Club(user, "Coach FC", "Stade", "Ville", "France");
        club.customize("Supporters", "lion", "classique", "#008844", "#FFFFFF", "#002211");
        clubs.saveAndFlush(club);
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
        return new Round(match, competition, own, real.getFirst(), shared, (10 * 77 + 88) / 11.0, season, club.getId(), first);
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

    private record Round(long match, long competition, long ownTeam, long opponentTeam, long sharedCatalogId, double ownRating,
                         long season, long club, long opponentRealClub) {
    }
}
