package com.malo.coach.calendar;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

final class CareerMultiRowInsert {
    private static final int ROWS_PER_STATEMENT = 256;

    private CareerMultiRowInsert() {}

    // Spring expands each Object[] into a parenthesized tuple of bound parameters.
    static void execute(NamedParameterJdbcTemplate jdbc, String sql, List<Object[]> rows) {
        for (int start = 0; start < rows.size(); start += ROWS_PER_STATEMENT) {
            int end = Math.min(start + ROWS_PER_STATEMENT, rows.size());
            jdbc.update(sql, Map.of("rows", rows.subList(start, end)));
        }
    }
}
