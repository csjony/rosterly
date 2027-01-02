package com.rosterly.rules;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * Checks a proposed shift for one employee against their other shifts and approved leave.
 * Pure functions with no database access, so every rule is unit tested on its own.
 */
public final class RosterRules {

    /** A shift as the rules see it: start inclusive, end exclusive. */
    public record Interval(Instant start, Instant end) {
        public Duration length() {
            return Duration.between(start, end);
        }

        boolean overlaps(Interval other) {
            return start.isBefore(other.end) && other.start.isBefore(end);
        }
    }

    /** Approved leave, whole days in the team's time zone, both ends inclusive. */
    public record LeaveDays(LocalDate first, LocalDate last) {}

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("EEE d MMM HH:mm");

    private RosterRules() {}

    public static List<Violation> check(
            Interval proposed, Collection<Interval> otherShifts, Collection<LeaveDays> leave, RosterPolicy policy) {
        List<Violation> out = new ArrayList<>();
        if (!proposed.end().isAfter(proposed.start())) {
            out.add(new Violation(Violation.INVALID_TIMES, "The shift must end after it starts."));
            return out;
        }
        if (proposed.length().compareTo(policy.maxShift()) > 0) {
            out.add(new Violation(Violation.SHIFT_TOO_LONG,
                    "The shift is %s long; the limit is %s.".formatted(hours(proposed.length()), hours(policy.maxShift()))));
            return out; // the other rules are about a day's work, not about a slip in the date
        }

        for (Interval other : otherShifts) {
            if (proposed.overlaps(other)) {
                out.add(new Violation(Violation.OVERLAP,
                        "It overlaps the shift starting " + format(other.start(), policy) + "."));
            } else {
                boolean after = !other.start().isBefore(proposed.end());
                Duration gap = after
                        ? Duration.between(proposed.end(), other.start())
                        : Duration.between(other.end(), proposed.start());
                if (gap.compareTo(policy.minRest()) < 0) {
                    out.add(new Violation(Violation.REST_TOO_SHORT,
                            "Only %s rest next to the shift starting %s; at least %s is required."
                                    .formatted(hours(gap), format(other.start(), policy), hours(policy.minRest()))));
                }
            }
        }

        // A night shift from Sunday into Monday counts in both weeks, each with its own hours.
        LocalDate weekStart = ZonedDateTime.ofInstant(proposed.start(), policy.zone()).toLocalDate()
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        while (weekStart.atStartOfDay(policy.zone()).toInstant().isBefore(proposed.end())) {
            Interval week = new Interval(
                    weekStart.atStartOfDay(policy.zone()).toInstant(),
                    weekStart.plusWeeks(1).atStartOfDay(policy.zone()).toInstant());
            Duration weekly = clip(proposed, week);
            for (Interval other : otherShifts) {
                weekly = weekly.plus(clip(other, week));
            }
            if (weekly.compareTo(policy.maxWeekly()) > 0) {
                int weekNo = weekStart.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
                out.add(new Violation(Violation.WEEKLY_HOURS, "That makes %s in week %d; the limit is %s."
                        .formatted(hours(weekly), weekNo, hours(policy.maxWeekly()))));
            }
            weekStart = weekStart.plusWeeks(1);
        }

        for (LeaveDays days : leave) {
            Interval off = new Interval(
                    days.first().atStartOfDay(policy.zone()).toInstant(),
                    days.last().plusDays(1).atStartOfDay(policy.zone()).toInstant());
            if (proposed.overlaps(off)) {
                out.add(new Violation(Violation.ON_LEAVE,
                        "The employee is on approved leave from %s to %s.".formatted(days.first(), days.last())));
            }
        }
        return out;
    }

    /** Working days in a leave request, for the annual allowance: Monday to Friday, less the days the team is closed. */
    public static int workingDays(LocalDate first, LocalDate last, Set<LocalDate> closed) {
        int days = 0;
        for (LocalDate d = first; !d.isAfter(last); d = d.plusDays(1)) {
            switch (d.getDayOfWeek()) {
                case SATURDAY, SUNDAY -> { }
                default -> days += closed.contains(d) ? 0 : 1;
            }
        }
        return days;
    }

    private static Duration clip(Interval shift, Interval window) {
        Instant start = shift.start().isAfter(window.start()) ? shift.start() : window.start();
        Instant end = shift.end().isBefore(window.end()) ? shift.end() : window.end();
        return end.isAfter(start) ? Duration.between(start, end) : Duration.ZERO;
    }

    private static String format(Instant at, RosterPolicy policy) {
        return TIME.format(ZonedDateTime.ofInstant(at, policy.zone()));
    }

    static String hours(Duration d) {
        long minutes = d.toMinutes();
        return minutes % 60 == 0 ? (minutes / 60) + "h" : "%dh%02d".formatted(minutes / 60, minutes % 60);
    }
}
