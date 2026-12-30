package com.rosterly.demo;

import com.rosterly.rules.RosterPolicy;
import com.rosterly.rules.RosterRules;
import com.rosterly.rules.RosterRules.Interval;
import com.rosterly.rules.RosterRules.LeaveDays;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * A believable month at Harbour Street Clinic for the public demo: last week, this week and next
 * week rostered, the week after left empty to show "copy week". Shifts go to people of the right
 * position, fairly against their contracted hours, and every one passes the working-time rules;
 * a slot nobody can take stays open. On top: someone off sick today, leave booked and requested,
 * and a few days of activity. Dates are relative to today, so the demo never looks stale.
 */
@Component
public class DemoData {

    private record Slot(String position, String from, String to) {}

    private record Person(long id, String name, String position, int contractMinutes) {}

    private static final List<Slot> WEEKDAY = List.of(
            new Slot("reception", "07:30", "15:30"), new Slot("reception", "10:00", "18:00"), new Slot("reception", "12:30", "20:30"),
            new Slot("nurse", "08:00", "16:00"), new Slot("nurse", "11:30", "19:30"),
            new Slot("doctor", "08:00", "16:30"), new Slot("doctor", "11:30", "20:00"),
            new Slot("assistant", "09:00", "17:00"));
    private static final List<Slot> SATURDAY = List.of(
            new Slot("reception", "09:00", "13:00"), new Slot("nurse", "09:00", "13:00"), new Slot("doctor", "09:00", "13:00"));

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM");

    private final JdbcTemplate db;
    private final Clock clock;

    public DemoData(JdbcTemplate db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    /** Replaces every shift, leave request and activity line of the first team with the demo month. */
    @Transactional
    public void reset() {
        var team = db.queryForMap("SELECT id, time_zone FROM teams ORDER BY id LIMIT 1");
        long teamId = ((Number) team.get("id")).longValue();
        ZoneId zone = ZoneId.of((String) team.get("time_zone"));
        RosterPolicy policy = RosterPolicy.standard(zone);
        List<Person> people = db.query("""
                SELECT id, name, position, contract_minutes FROM employees
                WHERE team_id = ? AND role = 'EMPLOYEE' AND active ORDER BY id""",
                (rs, i) -> new Person(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getInt(4)), teamId);
        if (people.isEmpty()) {
            return;
        }
        long manager = db.queryForObject("SELECT id FROM employees WHERE team_id = ? AND role = 'MANAGER' ORDER BY id LIMIT 1", Long.class, teamId);

        db.update("DELETE FROM roster_events WHERE team_id = ?", teamId);
        db.update("DELETE FROM leave_requests WHERE employee_id IN (SELECT id FROM employees WHERE team_id = ?)", teamId);
        db.update("DELETE FROM shifts WHERE team_id = ?", teamId);
        db.update("DELETE FROM closed_days WHERE team_id = ?", teamId);

        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, zone);
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Map<String, Person> byName = new HashMap<>();
        people.forEach(p -> byName.put(p.name().split(" ")[p.name().startsWith("Dr ") ? 1 : 0], p));

        // Leave that's already approved, so the rota is built around it.
        Map<Long, List<LeaveDays>> leave = new HashMap<>();
        approved(byName.get("Leo"), monday.plusDays(9), monday.plusDays(11), "ANNUAL", "Wedding in Lisbon", manager, leave, now.minus(Duration.ofDays(12)));
        approved(byName.get("Mei"), monday.plusDays(3), monday.plusDays(4), "ANNUAL", "Conference", manager, leave, now.minus(Duration.ofDays(20)));

        // The clinic closes on bank holidays; a year ahead, so the coverage page is right however far you look.
        monday.minusDays(28).datesUntil(monday.plusYears(1)).filter(DemoData::bankHoliday)
                .forEach(day -> db.update("INSERT INTO closed_days (team_id, closed_on) VALUES (?, ?)", teamId, day));

        // Three weeks of shifts, filled fairly against contracts and the rules.
        Map<Long, List<Interval>> booked = new HashMap<>();
        Map<String, Integer> weekMinutes = new HashMap<>();
        for (int d = -7; d < 14; d++) {
            LocalDate date = monday.plusDays(d);
            List<Slot> slots = bankHoliday(date) ? List.of() : switch (date.getDayOfWeek()) {
                case SATURDAY -> SATURDAY;
                case SUNDAY -> List.of();
                default -> WEEKDAY;
            };
            String week = date.with(DayOfWeek.MONDAY).toString();
            for (Slot slot : slots) {
                Interval when = new Interval(at(date, slot.from(), zone), at(date, slot.to(), zone));
                int minutes = (int) when.length().toMinutes();
                Person pick = people.stream()
                        .filter(p -> p.position().equals(slot.position()))
                        .filter(p -> weekMinutes.getOrDefault(p.id() + week, 0) + minutes <= p.contractMinutes() + 30)
                        .filter(p -> RosterRules.check(when, booked.getOrDefault(p.id(), List.of()), leave.getOrDefault(p.id(), List.of()), policy).isEmpty())
                        .min(Comparator.comparingDouble((Person p) -> weekMinutes.getOrDefault(p.id() + week, 0) / (double) Math.max(1, p.contractMinutes()))
                                .thenComparingLong(p -> (p.id() * 7 + date.getDayOfMonth()) % 5))
                        .orElse(null);
                Long id = db.queryForObject("INSERT INTO shifts (team_id, employee_id, position, starts_at, ends_at, created_at) VALUES (?, ?, ?, ?, ?, ?) RETURNING id",
                        Long.class, teamId, pick == null ? null : pick.id(), slot.position(),
                        when.start().atZone(zone).toOffsetDateTime(), when.end().atZone(zone).toOffsetDateTime(),
                        Timestamp.from(now.minus(Duration.ofDays(10))));
                if (pick != null) {
                    booked.computeIfAbsent(pick.id(), k -> new ArrayList<>()).add(when);
                    weekMinutes.merge(pick.id() + week, minutes, Integer::sum);
                }
            }
        }

        // Someone called in sick this morning: their shift today is open for cover.
        Person sick = people.stream().filter(p -> firstShiftDay(p, today, today, zone) != null)
                .filter(p -> p.position().equals("nurse")).findFirst()
                .orElse(people.stream().filter(p -> firstShiftDay(p, today, today, zone) != null).findFirst().orElse(null));
        String sickNote = "";
        if (sick != null) {
            long freed = db.update("UPDATE shifts SET employee_id = NULL WHERE employee_id = ? AND starts_at >= ? AND starts_at < ?",
                    sick.id(), today.atStartOfDay(zone).toOffsetDateTime(), today.plusDays(1).atStartOfDay(zone).toOffsetDateTime());
            approved(sick, today, today, "SICK", "Flu", manager, leave, now.minus(Duration.ofMinutes(95)));
            sickNote = freed > 0 ? "; %d shift%s became open".formatted(freed, freed == 1 ? "" : "s") : "";
        }

        // Requests waiting for the manager, one of them clashing with shifts already booked.
        LocalDate anaDay = firstShiftDay(byName.get("Ana"), monday.plusDays(9), monday.plusDays(12), zone);
        LocalDate benDay = firstShiftDay(byName.get("Ben"), monday.plusDays(8), monday.plusDays(12), zone);
        anaDay = anaDay == null ? monday.plusDays(11) : anaDay;
        benDay = benDay == null ? monday.plusDays(10) : benDay;
        pending(byName.get("Ana"), anaDay, anaDay, "ANNUAL", "Long weekend away", now.minus(Duration.ofHours(26)));
        pending(byName.get("Kwame"), monday.plusDays(14), monday.plusDays(18), "ANNUAL", "Family visit", now.minus(Duration.ofHours(5)));
        pending(byName.get("Ben"), benDay, benDay, "UNPAID", "Moving house", now.minus(Duration.ofMinutes(50)));

        // A few days of activity, oldest first.
        event(teamId, manager, "week_copied", "Morgan Reyes copied the week of %s into the week of %s: %d shifts".formatted(DateTimeFormatter.ofPattern("d MMM").format(monday.minusDays(7)), DateTimeFormatter.ofPattern("d MMM").format(monday.plusDays(7)), 43), now.minus(Duration.ofDays(6)));
        event(teamId, manager, "leave_approved", "Morgan Reyes approved Leo Martin's annual leave from %s to %s".formatted(DAY.format(monday.plusDays(9)), DAY.format(monday.plusDays(11))), now.minus(Duration.ofDays(5)));
        claimLine(teamId, people, "reception", now.minus(Duration.ofDays(3)), zone);
        event(teamId, manager, "shift_changed", "Morgan Reyes moved a doctor shift from %s to the afternoon".formatted(DAY.format(monday.plusDays(8))), now.minus(Duration.ofDays(2)));
        if (byName.get("Ana") != null) {
            event(teamId, byName.get("Ana").id(), "leave_requested", "Ana Lima asked for annual leave on " + DAY.format(anaDay), now.minus(Duration.ofHours(26)));
        }
        if (byName.get("Kwame") != null) {
            event(teamId, byName.get("Kwame").id(), "leave_requested", "Kwame Owusu asked for annual leave from %s to %s".formatted(DAY.format(monday.plusDays(14)), DAY.format(monday.plusDays(18))), now.minus(Duration.ofHours(5)));
        }
        if (sick != null && !sickNote.isEmpty()) {
            event(teamId, manager, "leave_approved", "Morgan Reyes approved %s's sick leave today%s".formatted(sick.name(), sickNote), now.minus(Duration.ofMinutes(95)));
        }
        if (byName.get("Ben") != null) {
            event(teamId, byName.get("Ben").id(), "leave_requested", "Ben Carter asked for unpaid leave on " + DAY.format(benDay), now.minus(Duration.ofMinutes(50)));
        }
    }

    /** The first day from first to last (inclusive) on which the person has a shift, or null. */
    private LocalDate firstShiftDay(Person p, LocalDate first, LocalDate last, ZoneId zone) {
        if (p == null) {
            return null;
        }
        var starts = db.queryForList("SELECT starts_at FROM shifts WHERE employee_id = ? AND starts_at >= ? AND starts_at < ? ORDER BY starts_at DESC LIMIT 1",
                OffsetDateTime.class, p.id(), first.atStartOfDay(zone).toOffsetDateTime(), last.plusDays(1).atStartOfDay(zone).toOffsetDateTime());
        return starts.isEmpty() ? null : starts.get(0).atZoneSameInstant(zone).toLocalDate();
    }

    private void approved(Person p, LocalDate first, LocalDate last, String type, String reason, long manager,
            Map<Long, List<LeaveDays>> leave, Instant at) {
        if (p == null) {
            return;
        }
        db.update("""
                INSERT INTO leave_requests (employee_id, first_day, last_day, type, status, reason, decided_by, decided_at, created_at)
                VALUES (?, ?, ?, ?, 'APPROVED', ?, ?, ?, ?)""",
                p.id(), first, last, type, reason, manager, Timestamp.from(at), Timestamp.from(at.minus(Duration.ofHours(3))));
        leave.computeIfAbsent(p.id(), k -> new ArrayList<>()).add(new LeaveDays(first, last));
    }

    private void pending(Person p, LocalDate first, LocalDate last, String type, String reason, Instant at) {
        if (p != null) {
            db.update("INSERT INTO leave_requests (employee_id, first_day, last_day, type, status, reason, created_at) VALUES (?, ?, ?, ?, 'PENDING', ?, ?)",
                    p.id(), first, last, type, reason, Timestamp.from(at));
        }
    }

    private void event(long teamId, long actor, String type, String summary, Instant at) {
        db.update("INSERT INTO roster_events (team_id, actor_id, type, summary, occurred_at) VALUES (?, ?, ?, ?, ?)",
                teamId, actor, type, summary, Timestamp.from(at));
    }

    /** "Priya Nair took the open reception shift on ..." for a shift that person really has. */
    private void claimLine(long teamId, List<Person> people, String position, Instant at, ZoneId zone) {
        for (Person p : people) {
            if (!p.position().equals(position)) {
                continue;
            }
            var starts = db.queryForList("SELECT starts_at FROM shifts WHERE employee_id = ? AND starts_at > ? ORDER BY starts_at LIMIT 1",
                    OffsetDateTime.class, p.id(), clock.instant().atOffset(java.time.ZoneOffset.UTC));
            if (!starts.isEmpty()) {
                event(teamId, p.id(), "shift_claimed", "%s took the open %s shift on %s".formatted(p.name(), position, DAY.format(starts.get(0).atZoneSameInstant(zone))), at);
                return;
            }
        }
    }

    /** England's bank holidays, when the clinic is closed; a weekend one moves to the next weekday. */
    static boolean bankHoliday(LocalDate d) {
        int y = d.getYear();
        LocalDate easter = easter(y); // for Good Friday and Easter Monday
        java.util.Set<LocalDate> days = new java.util.HashSet<>(List.of(
                easter.minusDays(2), easter.plusDays(1),
                LocalDate.of(y, 5, 1).with(TemporalAdjusters.firstInMonth(DayOfWeek.MONDAY)),
                LocalDate.of(y, 5, 31).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
                LocalDate.of(y, 8, 31).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))));
        LocalDate newYear = LocalDate.of(y, 1, 1);
        days.add(newYear.getDayOfWeek() == DayOfWeek.SATURDAY ? newYear.plusDays(2) : newYear.getDayOfWeek() == DayOfWeek.SUNDAY ? newYear.plusDays(1) : newYear);
        LocalDate xmas = LocalDate.of(y, 12, 25);
        switch (xmas.getDayOfWeek()) {
            case FRIDAY -> { days.add(xmas); days.add(xmas.plusDays(3)); }
            case SATURDAY -> { days.add(xmas.plusDays(2)); days.add(xmas.plusDays(3)); }
            case SUNDAY -> { days.add(xmas.plusDays(1)); days.add(xmas.plusDays(2)); }
            default -> { days.add(xmas); days.add(xmas.plusDays(1)); }
        }
        return days.contains(d);
    }

    /** Easter Sunday, by the anonymous Gregorian algorithm. */
    private static LocalDate easter(int y) {
        int a = y % 19, b = y / 100, c = y % 100, d = b / 4, e = b % 4, f = (b + 8) / 25, g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30, i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451, month = (h + l - 7 * m + 114) / 31, day = (h + l - 7 * m + 114) % 31 + 1;
        return LocalDate.of(y, month, day);
    }

    private static Instant at(LocalDate date, String time, ZoneId zone) {
        return date.atTime(LocalTime.parse(time)).atZone(zone).toInstant();
    }
}
