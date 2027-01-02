package com.rosterly.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.rosterly.rules.RosterRules.Interval;
import com.rosterly.rules.RosterRules.LeaveDays;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RosterRulesTest {

    private static final ZoneId LONDON = ZoneId.of("Europe/London");
    private static final RosterPolicy POLICY = RosterPolicy.standard(LONDON);

    private static Instant at(String local) {
        return LocalDateTime.parse(local).atZone(LONDON).toInstant();
    }

    private static Interval shift(String start, String end) {
        return new Interval(at(start), at(end));
    }

    private static List<String> codes(List<Violation> violations) {
        return violations.stream().map(Violation::code).toList();
    }

    @Test
    void cleanShiftPasses() {
        assertThat(RosterRules.check(shift("2027-01-04T09:00", "2027-01-04T17:00"), List.of(), List.of(), POLICY))
                .isEmpty();
    }

    @Test
    void endMustBeAfterStart() {
        assertThat(codes(RosterRules.check(shift("2027-01-04T09:00", "2027-01-04T09:00"), List.of(), List.of(), POLICY)))
                .containsExactly(Violation.INVALID_TIMES);
    }

    @Test
    void shiftLongerThanTwelveHoursIsRejected() {
        assertThat(codes(RosterRules.check(shift("2027-01-04T06:00", "2027-01-04T18:30"), List.of(), List.of(), POLICY)))
                .containsExactly(Violation.SHIFT_TOO_LONG);
    }

    @Test
    void overlappingShiftIsRejected() {
        var other = shift("2027-01-04T12:00", "2027-01-04T20:00");
        var result = RosterRules.check(shift("2027-01-04T09:00", "2027-01-04T13:00"), List.of(other), List.of(), POLICY);
        assertThat(codes(result)).containsExactly(Violation.OVERLAP);
        assertThat(result.getFirst().message()).contains("Mon 4 Jan 12:00");
    }

    @Test
    void backToBackShiftsHaveNoRest() {
        var before = shift("2027-01-04T06:00", "2027-01-04T09:00");
        var result = RosterRules.check(shift("2027-01-04T09:00", "2027-01-04T12:00"), List.of(before), List.of(), POLICY);
        assertThat(codes(result)).containsExactly(Violation.REST_TOO_SHORT);
        assertThat(result.getFirst().message()).contains("Only 0h rest");
    }

    @Test
    void restIsCheckedOnBothSides() {
        var late = shift("2027-01-04T14:00", "2027-01-04T22:00");
        var early = shift("2027-01-05T06:00", "2027-01-05T14:00");
        assertThat(codes(RosterRules.check(early, List.of(late), List.of(), POLICY))).containsExactly(Violation.REST_TOO_SHORT);
        assertThat(codes(RosterRules.check(late, List.of(early), List.of(), POLICY))).containsExactly(Violation.REST_TOO_SHORT);
        var nextDayLate = shift("2027-01-05T09:00", "2027-01-05T17:00");
        assertThat(RosterRules.check(nextDayLate, List.of(late), List.of(), POLICY)).isEmpty();
    }

    @Test
    void weeklyHoursCountOnlyTheSameIsoWeek() {
        // Monday to Friday, 10 hours a day = 50 hours.
        var week = List.of(
                shift("2027-01-04T08:00", "2027-01-04T18:00"),
                shift("2027-01-05T08:00", "2027-01-05T18:00"),
                shift("2027-01-06T08:00", "2027-01-06T18:00"),
                shift("2027-01-07T08:00", "2027-01-07T18:00"));
        var friday = shift("2027-01-08T08:00", "2027-01-08T18:00");
        var result = RosterRules.check(friday, week, List.of(), POLICY);
        assertThat(codes(result)).containsExactly(Violation.WEEKLY_HOURS);
        assertThat(result.getFirst().message()).contains("50h in week 1");

        // The following Monday starts a new week.
        var nextMonday = shift("2027-01-11T08:00", "2027-01-11T18:00");
        assertThat(RosterRules.check(nextMonday, week, List.of(), POLICY)).isEmpty();
    }

    @Test
    void approvedLeaveBlocksShiftsOnThoseDays() {
        var leave = List.of(new LeaveDays(LocalDate.of(2027, 1, 6), LocalDate.of(2027, 1, 7)));
        assertThat(codes(RosterRules.check(shift("2027-01-07T22:00", "2027-01-08T02:00"), List.of(), leave, POLICY)))
                .containsExactly(Violation.ON_LEAVE);
        assertThat(RosterRules.check(shift("2027-01-08T00:00", "2027-01-08T06:00"), List.of(), leave, POLICY)).isEmpty();
    }

    @Test
    void daylightSavingChangeIsHandledInTheTeamZone() {
        // Clocks go forward on 28 March 2027 in London: 01:00 to 09:00 local is only 7 real hours.
        var dstNight = shift("2027-03-28T00:00", "2027-03-28T09:00");
        assertThat(dstNight.length().toHours()).isEqualTo(8);
        assertThat(RosterRules.check(dstNight, List.of(), List.of(), POLICY)).isEmpty();
    }

    @Test
    void aNightFromSundayIntoMondayCountsInBothWeeks() {
        // 47 hours are already planned in the week that starts on Monday 11 January.
        var nextWeek = List.of(
                shift("2027-01-12T08:00", "2027-01-12T20:00"),
                shift("2027-01-13T08:00", "2027-01-13T20:00"),
                shift("2027-01-14T08:00", "2027-01-14T20:00"),
                shift("2027-01-15T08:00", "2027-01-15T19:00"));
        var sundayNight = shift("2027-01-10T20:00", "2027-01-11T06:00");
        var result = RosterRules.check(sundayNight, nextWeek, List.of(), POLICY);
        assertThat(codes(result)).containsExactly(Violation.WEEKLY_HOURS);
        assertThat(result.getFirst().message()).contains("53h in week 2");
    }

    @Test
    void workingDaysSkipWeekends() {
        assertThat(RosterRules.workingDays(LocalDate.of(2027, 1, 8), LocalDate.of(2027, 1, 11), Set.of())).isEqualTo(2);
        assertThat(RosterRules.workingDays(LocalDate.of(2027, 1, 9), LocalDate.of(2027, 1, 10), Set.of())).isZero();
        // A bank holiday in the middle of someone's leave doesn't use up a day of it.
        assertThat(RosterRules.workingDays(LocalDate.of(2027, 3, 25), LocalDate.of(2027, 3, 30),
                Set.of(LocalDate.of(2027, 3, 26), LocalDate.of(2027, 3, 29)))).isEqualTo(2);
    }
}
