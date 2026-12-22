package com.rosterly.demo;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * A believable fortnight for the public demo: this week and next for the first team,
 * reception and nurse shifts that follow the rest and weekly-hours rules, two open
 * shifts that leave coverage gaps, and leave requests waiting for the manager.
 * Dates are relative to today, so the demo never looks stale.
 */
@Component
public class DemoData {

    private record Slot(String position, String from, String to, int person) {}

    // person: index into the team's employees (managers excluded), or -1 for an open shift.
    private static final List<List<Slot>> WEEK = List.of(
            List.of(new Slot("reception", "07:00", "15:00", 0), new Slot("reception", "13:00", "21:00", 2), new Slot("nurse", "08:00", "18:00", 1)),
            List.of(new Slot("reception", "07:00", "15:00", 1), new Slot("reception", "13:00", "21:00", 3), new Slot("nurse", "08:00", "18:00", -1)),
            List.of(new Slot("reception", "07:00", "15:00", 0), new Slot("reception", "13:00", "21:00", 2), new Slot("nurse", "08:00", "18:00", 1)),
            List.of(new Slot("reception", "07:00", "15:00", 1), new Slot("reception", "13:00", "21:00", 3), new Slot("nurse", "08:00", "18:00", -1)),
            List.of(new Slot("reception", "07:00", "15:00", 0), new Slot("reception", "13:00", "21:00", 2), new Slot("nurse", "08:00", "18:00", 1)),
            List.of(new Slot("reception", "09:00", "17:00", 0), new Slot("nurse", "08:00", "18:00", 3)),
            List.of(new Slot("reception", "09:00", "17:00", 2)));

    private final JdbcTemplate db;
    private final Clock clock;

    public DemoData(JdbcTemplate db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    /** Replaces every shift and leave request of the first team with the demo fortnight. */
    @Transactional
    public void reset() {
        var team = db.queryForMap("SELECT id, time_zone FROM teams ORDER BY id LIMIT 1");
        long teamId = ((Number) team.get("id")).longValue();
        ZoneId zone = ZoneId.of((String) team.get("time_zone"));
        List<Long> people = db.queryForList(
                "SELECT id FROM employees WHERE team_id = ? AND role = 'EMPLOYEE' AND active ORDER BY id", Long.class, teamId);
        if (people.isEmpty()) {
            return;
        }

        db.update("DELETE FROM leave_requests WHERE employee_id IN (SELECT id FROM employees WHERE team_id = ?)", teamId);
        db.update("DELETE FROM shifts WHERE team_id = ?", teamId);

        LocalDate monday = LocalDate.now(clock.withZone(zone)).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for (int week = 0; week < 2; week++) {
            for (int day = 0; day < 7; day++) {
                LocalDate date = monday.plusDays(week * 7L + day);
                for (Slot s : WEEK.get(day)) {
                    Long employee = s.person() < 0 ? null : people.get(s.person() % people.size());
                    db.update("INSERT INTO shifts (team_id, employee_id, position, starts_at, ends_at) VALUES (?, ?, ?, ?, ?)",
                            teamId, employee, s.position(), at(date, s.from(), zone), at(date, s.to(), zone));
                }
            }
        }

        LocalDate nextFriday = monday.plusDays(11);
        db.update("INSERT INTO leave_requests (employee_id, first_day, last_day, type, status, reason) VALUES (?, ?, ?, 'ANNUAL', 'PENDING', ?)",
                people.get(2 % people.size()), nextFriday, nextFriday, "Long weekend away");
        db.update("INSERT INTO leave_requests (employee_id, first_day, last_day, type, status, reason) VALUES (?, ?, ?, 'ANNUAL', 'PENDING', ?)",
                people.get(3 % people.size()), monday.plusDays(14), monday.plusDays(18), "Family visit");
    }

    private static OffsetDateTime at(LocalDate date, String time, ZoneId zone) {
        return date.atTime(LocalTime.parse(time)).atZone(zone).toOffsetDateTime();
    }
}
