package com.malo.coach.calendar;

import com.malo.coach.catalog.organization.League;
import com.malo.coach.catalog.organization.RealClub;
import com.malo.coach.catalog.organization.RealClubRepository;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChampionsLeagueDrawServiceTest {
    private final Map<Long, List<Long>> rankings = new HashMap<>();
    private final ChampionsLeagueDrawService draws;

    ChampionsLeagueDrawServiceTest() {
        var repository = mock(RealClubRepository.class);
        Map<Long, RealClub> clubs = new HashMap<>();
        for (long leagueId = 1; leagueId <= 5; leagueId++) {
            var league = mock(League.class);
            when(league.getId()).thenReturn(leagueId);
            when(league.getDivisionLevel()).thenReturn((short) 1);
            List<Long> ranking = new ArrayList<>();
            for (long position = 1; position <= 6; position++) {
                long clubId = leagueId * 100 + position;
                var club = mock(RealClub.class);
                when(club.getId()).thenReturn(clubId);
                when(club.getLeague()).thenReturn(league);
                clubs.put(clubId, club);
                ranking.add(clubId);
            }
            rankings.put(leagueId, ranking);
        }
        when(repository.findAllById(any())).thenAnswer(invocation -> {
            Iterable<Long> ids = invocation.getArgument(0);
            List<RealClub> matches = new ArrayList<>();
            ids.forEach(id -> {
                if (clubs.containsKey(id)) {
                    matches.add(clubs.get(id));
                }
            });
            return matches;
        });
        draws = new ChampionsLeagueDrawService(repository);
    }

    @Test
    void respectsQuotasAndRankingsWithOrWithoutThePlayerClub() {
        for (boolean includePlayer : List.of(true, false)) {
            var participants = draws.prepare(2L, includePlayer, rankings, new Random(42)).participants();
            assertEquals(24, Set.copyOf(participants).size());
            assertEquals(includePlayer ? 1 : 0, participants.stream().filter(p -> p.playerControlled()).count());
            rankings.forEach((leagueId, ranking) -> {
                var qualified = participants.stream().filter(p -> p.leagueId() == leagueId).toList();
                assertEquals(leagueId == 2 ? 4 : 5, qualified.size());
                var realClubIds = qualified.stream().filter(p -> !p.playerControlled())
                        .map(p -> p.realClubId()).toList();
                assertEquals(ranking.subList(0, realClubIds.size()), realClubIds);
            });
        }
    }

    @Test
    void generatesBalancedFixturesForMultipleReproducibleDraws() {
        var first = draws.prepare(1L, true, rankings, new Random(42));
        assertEquals(first, draws.prepare(1L, true, rankings, new Random(42)));
        assertNotEquals(first.fixtures(), draws.prepare(1L, true, rankings, new Random(43)).fixtures());

        for (int seed = 0; seed < 100; seed++) {
            for (long domesticLeagueId = 1; domesticLeagueId <= 5; domesticLeagueId++) {
                assertSchedule(draws.prepare(domesticLeagueId, seed % 2 == 0, rankings, new Random(seed)));
            }
        }
    }

    private static void assertSchedule(ChampionsLeagueDrawService.Draw draw) {
        assertEquals(24, draw.participants().size());
        assertEquals(24, Set.copyOf(draw.participants()).size());
        assertEquals(72, draw.fixtures().size());
        for (int round = 1; round <= 6; round++) {
            int matchday = round;
            var fixtures = draw.fixtures().stream().filter(f -> f.round() == matchday).toList();
            assertEquals(12, fixtures.size());
            Set<ChampionsLeagueDrawService.Participant> teams = new HashSet<>();
            for (var fixture : fixtures) {
                assertTrue(teams.add(fixture.home()));
                assertTrue(teams.add(fixture.away()));
            }
            assertEquals(Set.copyOf(draw.participants()), teams);
        }

        for (var team : draw.participants()) {
            var home = draw.fixtures().stream().filter(f -> f.home().equals(team)).toList();
            var away = draw.fixtures().stream().filter(f -> f.away().equals(team)).toList();
            assertEquals(3, home.size());
            assertEquals(3, away.size());
            Set<ChampionsLeagueDrawService.Participant> opponents = new HashSet<>();
            home.forEach(f -> assertTrue(opponents.add(f.away())));
            away.forEach(f -> assertTrue(opponents.add(f.home())));
            assertEquals(6, opponents.size());

            var byLeague = new HashMap<Long, Integer>();
            for (var opponent : opponents) {
                assertNotEquals(team.leagueId(), opponent.leagueId());
                assertTrue(byLeague.merge(opponent.leagueId(), 1, Integer::sum) <= 2);
            }
        }
    }

    @Test
    void rejectsMissingLeaguesIncompleteRankingsAndInvalidClubs() {
        var invalid = new HashMap<>(rankings);
        invalid.remove(5L);
        assertThrows(IllegalArgumentException.class, () -> draws.prepare(1, false, invalid, new Random(42)));

        invalid.put(5L, List.of(501L, 502L, 503L, 504L));
        assertThrows(IllegalArgumentException.class, () -> draws.prepare(1, false, invalid, new Random(42)));

        invalid.put(5L, List.of(501L, 502L, 503L, 504L, 501L));
        assertThrows(IllegalArgumentException.class, () -> draws.prepare(1, false, invalid, new Random(42)));

        invalid.put(5L, List.of(501L, 502L, 503L, 504L, 999L));
        assertThrows(IllegalArgumentException.class, () -> draws.prepare(1, false, invalid, new Random(42)));

        invalid.put(5L, rankings.get(4L));
        invalid.put(4L, rankings.get(5L));
        assertThrows(IllegalArgumentException.class, () -> draws.prepare(1, false, invalid, new Random(42)));
    }
}
