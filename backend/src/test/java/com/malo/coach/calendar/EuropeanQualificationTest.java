package com.malo.coach.calendar;

import com.malo.coach.club.EuropeanChoice;
import com.malo.coach.catalog.organization.League;
import com.malo.coach.catalog.organization.LeagueRepository;
import com.malo.coach.catalog.organization.RealClub;
import com.malo.coach.catalog.organization.RealClubRepository;
import com.malo.coach.catalog.organization.RealClubRosterRepository;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EuropeanQualificationTest {
    private static final Map<Long, List<Long>> RANKINGS = LongStream.rangeClosed(1, 5).boxed().collect(
            Collectors.toMap(league -> league, league -> LongStream.rangeClosed(1, 10)
                    .mapToObj(rank -> league * 100 + rank).toList()));

    @Test
    void allocatesBothCompetitionsFromOneRankingForAllCountriesAndChoices() {
        for (long domestic = 1; domestic <= 5; domestic++) {
            long home = domestic;
            var extras = new java.util.HashSet<Long>();
            for (int seed = 0; seed < 100; seed++) {
                for (var choice : EuropeanChoice.values()) {
                    long drawSeed = seed * 12_345L;
                    var result = EuropeanQualification.firstSeason(domestic, RANKINGS, choice, new Random(drawSeed));
                    assertEquals(result, EuropeanQualification.firstSeason(domestic, RANKINGS, choice, new Random(drawSeed)));
                    assertNotEquals(domestic, result.extraLeagueId());
                    extras.add(result.extraLeagueId());
                    assertEquals(24, result.championsLeague().size());
                    assertEquals(16, result.europaLeague().size());
                    assertEquals(40, java.util.stream.Stream.concat(result.championsLeague().stream(),
                            result.europaLeague().stream()).distinct().count());
                    assertEquals(choice == EuropeanChoice.CHAMPIONS_LEAGUE ? 1 : 0,
                            result.championsLeague().stream().filter(p -> p.realClubId() == null).count());
                    assertEquals(choice == EuropeanChoice.EUROPA_LEAGUE ? 1 : 0,
                            result.europaLeague().stream().filter(p -> p.realClubId() == null).count());
                    for (long league : RANKINGS.keySet()) {
                        assertEquals(league == result.extraLeagueId() ? 4 : 3,
                                result.europaLeague().stream().filter(p -> p.leagueId() == league).count());
                        if (league != home) {
                            assertEquals(RANKINGS.get(league).subList(5, league == result.extraLeagueId() ? 9 : 8),
                                    result.europaLeague().stream().filter(p -> p.leagueId() == league)
                                            .map(EuropeanQualification.Participant::realClubId).toList());
                        }
                    }
                    var domesticEuropa = result.europaLeague().stream()
                            .filter(p -> p.leagueId() == home && p.realClubId() != null)
                            .map(EuropeanQualification.Participant::realClubId).toList();
                    int offset = choice == EuropeanChoice.CHAMPIONS_LEAGUE ? 3 : 4;
                    int count = choice == EuropeanChoice.EUROPA_LEAGUE ? 2 : 3;
                    assertEquals(RANKINGS.get(home).subList(offset, offset + count), domesticEuropa);
                }
            }
            assertEquals(4, extras.size());
        }
    }

    @Test
    void consumesTheSharedHistoricalReferenceAfterCatalogueFiltering() {
        var historical = InitialEuropeanRankings.load();
        var divisions = List.of(mockLeague(1, "Angleterre", "wikidata", "Q9448"),
                mockLeague(2, "France", "api-football", "61"), mockLeague(3, "Allemagne", "wikidata", "Q82595"),
                mockLeague(4, "Espagne", "wikidata", "Q324867"), mockLeague(5, "Italie", "api-football", "135"));
        var clubs = new java.util.ArrayList<RealClub>();
        var snapshots = new HashMap<Long, List<CareerOpponentRosterService.SnapshotPlayer>>();
        for (var league : divisions) {
            var ranking = historical.get(new InitialEuropeanRankings.Key(league.getSource(), league.getSourceLeagueId()));
            for (int rank = 1; rank <= 10; rank++) {
                if (league.getId() == 1 && rank == 5) continue;
                var key = ranking.get(rank - 1);
                var club = mock(RealClub.class);
                long id = league.getId() * 100 + rank;
                when(club.getId()).thenReturn(id);
                when(club.getLeague()).thenReturn(league);
                when(club.getSource()).thenReturn(key.source());
                when(club.getSourceClubId()).thenReturn(key.id());
                clubs.add(club);
                snapshots.put(id, List.of());
            }
        }
        var leagues = mock(LeagueRepository.class);
        var catalog = mock(RealClubRepository.class);
        var store = mock(ChampionsLeagueCalendarRepository.class);
        when(leagues.findAllById(RANKINGS.keySet())).thenReturn(divisions);
        when(catalog.findByLeague_IdIn(RANKINGS.keySet())).thenReturn(clubs);
        when(store.existingSnapshots(eq(1L), anyList())).thenReturn(snapshots);
        var rankings = new ChampionsLeagueRankings(leagues, catalog, mock(RealClubRosterRepository.class),
                store, new CareerOpponentLineupService(), new MatchScoreSimulator());
        var reference = rankings.resolve(1, "Angleterre", 1, RANKINGS.keySet(), Map.of(), true, new Random(42));
        var allocation = EuropeanQualification.firstSeason(1, reference, EuropeanChoice.EUROPA_LEAGUE, new Random(42));
        assertEquals(java.util.Arrays.asList(null, 106L, 107L), allocation.europaLeague().stream()
                .filter(p -> p.leagueId() == 1).map(EuropeanQualification.Participant::realClubId).toList());
    }

    private static League mockLeague(long id, String country, String source, String sourceId) {
        var league = mock(League.class);
        when(league.getId()).thenReturn(id);
        when(league.getCountry()).thenReturn(country);
        when(league.getDivisionLevel()).thenReturn((short) 1);
        when(league.getSource()).thenReturn(source);
        when(league.getSourceLeagueId()).thenReturn(sourceId);
        return league;
    }

    @Test
    void usesOfficialPositionsInLaterSeasons() {
        for (int position = 1; position <= 8; position++) {
            var result = EuropeanQualification.laterSeason(1, RANKINGS, position, new Random(42));
            assertEquals(position <= 4, result.championsLeague().stream().anyMatch(p -> p.realClubId() == null));
            assertEquals(position >= 5 && position <= 7,
                    result.europaLeague().stream().anyMatch(p -> p.realClubId() == null));
        }
    }

    @Test
    void skipsMissingHistoricalClubsInTheEligibleOrderAndRejectsShortOrDuplicateRankings() {
        var eligible = new HashMap<>(RANKINGS);
        eligible.put(1L, List.of(101L, 103L, 104L, 105L, 106L, 107L, 108L));
        assertEquals(List.of(106L, 107L, 108L), EuropeanQualification
                .firstSeason(1, eligible, EuropeanChoice.NONE, new Random(42)).europaLeague().stream()
                .filter(p -> p.leagueId() == 1).map(EuropeanQualification.Participant::realClubId).toList());
        eligible.put(1L, List.of(101L, 103L, 104L, 105L, 106L));
        assertThrows(IllegalArgumentException.class,
                () -> EuropeanQualification.firstSeason(1, eligible, EuropeanChoice.NONE, new Random(42)));
        eligible.put(1L, List.of(201L));
        assertThrows(IllegalArgumentException.class,
                () -> EuropeanQualification.firstSeason(1, eligible, EuropeanChoice.NONE, new Random(42)));
    }
}
