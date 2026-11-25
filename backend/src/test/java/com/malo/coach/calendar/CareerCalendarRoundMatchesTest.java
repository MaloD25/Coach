
package com.malo.coach.calendar;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CareerCalendarRoundMatchesTest {

    @Test
    void retrievesTeamsAndIdentifiesPlayerControlledClub()
            throws Exception {

        JdbcTemplate jdbc = mock(JdbcTemplate.class);

        var repository = new CareerCalendarRepository(jdbc);

        when(jdbc.query(
                anyString(),
                org.mockito.ArgumentMatchers.<RowMapper<CareerCalendarRepository.RoundMatch>>any(),
                eq(10L),
                eq(20L),
                eq(3)))
                .thenAnswer(invocation -> {

                    RowMapper<CareerCalendarRepository.RoundMatch> mapper = invocation.getArgument(1);

                    ResultSet row = mock(ResultSet.class);

                    when(row.getLong("fixture_id"))
                            .thenReturn(42L);

                    when(row.getString("home_team"))
                            .thenReturn("Mon Club");

                    when(row.getString("away_team"))
                            .thenReturn("FC Valmont");

                    when(row.getBoolean("home_player"))
                            .thenReturn(true);

                    when(row.getBoolean("away_player"))
                            .thenReturn(false);

                    return List.of(mapper.mapRow(row, 0));
                });

        var matches = repository.findRoundMatches(
                10L, 20L, 3);

        assertEquals(1, matches.size());

        var match = matches.getFirst();

        assertEquals(42L, match.fixtureId());
        assertEquals("Mon Club", match.homeTeam());
        assertEquals("FC Valmont", match.awayTeam());

        assertTrue(match.homePlayerControlled());
        assertFalse(match.awayPlayerControlled());
    }
}
