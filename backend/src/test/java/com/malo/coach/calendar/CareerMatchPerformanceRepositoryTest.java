package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CareerMatchPerformanceRepositoryTest {
    @Test
    void doesNotWriteAnEmptyStream() {
        var jdbc = new RecordingJdbc();
        new CareerMatchPerformanceRepository(jdbc).insertRows(Stream.empty());
        assertTrue(jdbc.commands.isEmpty());
    }

    @Test
    void bindsAllRowsInFullAndPartialBatches() {
        var jdbc = new RecordingJdbc();
        int size = CareerMatchPerformanceRepository.INSERT_BATCH_SIZE;
        var rows = IntStream.rangeClosed(0, size).mapToObj(index -> new Object[]{
                41L, 7L, (long) index, "Joueur ?", "BU", 90, 0, null,
        });

        new CareerMatchPerformanceRepository(jdbc).insertRows(rows);

        assertEquals(2, jdbc.commands.size());
        var full = jdbc.commands.getFirst();
        var partial = jdbc.commands.getLast();
        assertEquals(size * 8, full.parameters().length);
        assertEquals(8, partial.parameters().length);
        assertEquals(8L, partial.sql().chars().filter(character -> character == '?').count());
        assertEquals((long) size, partial.parameters()[2]);
        assertEquals("Joueur ?", partial.parameters()[3]);
        assertNull(partial.parameters()[7]);
    }

    private static final class RecordingJdbc extends JdbcTemplate {
        private final List<Command> commands = new ArrayList<>();

        @Override
        public int update(String sql, Object... args) {
            commands.add(new Command(sql, args));
            return args.length / 8;
        }
    }

    private record Command(String sql, Object[] parameters) {}
}
