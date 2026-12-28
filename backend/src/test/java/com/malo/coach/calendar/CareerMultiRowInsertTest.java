package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CareerMultiRowInsertTest {
    private static final String SQL = "INSERT INTO example (id, name) VALUES :rows";

    @Test
    void preservesOrderAndBindsValuesAcrossFullAndPartialStatements() {
        var jdbc = new RecordingTemplate();
        var rows = IntStream.range(0, 513).mapToObj(i -> new Object[]{i, "O'Brien ?"}).toList();
        CareerMultiRowInsert.execute(jdbc, SQL, List.of());
        assertEquals(List.of(), jdbc.sizes);
        CareerMultiRowInsert.execute(jdbc, SQL, rows);
        assertEquals(List.of(256, 256, 1), jdbc.sizes);
        assertEquals(rows, jdbc.received);
    }

    private static final class RecordingTemplate extends NamedParameterJdbcTemplate {
        private final List<Integer> sizes = new ArrayList<>();
        private final List<Object> received = new ArrayList<>();

        RecordingTemplate() {
            super(new JdbcTemplate());
        }

        @Override
        public int update(String sql, Map<String, ?> parameters) {
            assertEquals(SQL, sql);
            var rows = (List<?>) parameters.get("rows");
            sizes.add(rows.size());
            received.addAll(rows);
            return rows.size();
        }
    }
}
