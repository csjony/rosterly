package com.rosterly.service;

import java.time.LocalDate;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Days a team is closed, such as bank holidays: nobody is needed, and leave on them costs nothing. */
@Component
public class ClosedDays {
    private final JdbcTemplate db;

    public ClosedDays(JdbcTemplate db) {
        this.db = db;
    }

    public Set<LocalDate> between(Long teamId, LocalDate first, LocalDate last) {
        return Set.copyOf(db.queryForList(
                "SELECT closed_on FROM closed_days WHERE team_id = ? AND closed_on BETWEEN ? AND ?",
                LocalDate.class, teamId, first, last));
    }
}
