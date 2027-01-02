package com.rosterly.service;

import com.rosterly.domain.Employee;
import com.rosterly.domain.EmployeeRepository;
import com.rosterly.domain.LeaveRequestRepository;
import com.rosterly.domain.LeaveStatus;
import com.rosterly.domain.Shift;
import com.rosterly.domain.ShiftRepository;
import com.rosterly.domain.Team;
import com.rosterly.domain.TeamRepository;
import com.rosterly.rules.RosterPolicy;
import com.rosterly.rules.RosterRules;
import com.rosterly.rules.RosterRules.Interval;
import com.rosterly.rules.Violation;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShiftService {

    /** How far either side of a shift we look for neighbours (rest rule) and the same ISO week. */
    private static final Duration LOOKAROUND = Duration.ofDays(8);

    public record ShiftInput(Long employeeId, String position, Instant startsAt, Instant endsAt, String note) {}

    /** A copied shift that went in without its person, and why. */
    public record LeftOpen(String employeeName, String shift, List<Violation> violations) {}

    public record CopyResult(int created, int assigned, List<LeftOpen> leftOpen) {}

    private final ShiftRepository shifts;
    private final EmployeeRepository employees;
    private final TeamRepository teams;
    private final LeaveRequestRepository leave;
    private final CurrentUser currentUser;
    private final ActivityLog log;
    private final Clock clock;

    public ShiftService(ShiftRepository shifts, EmployeeRepository employees, TeamRepository teams,
            LeaveRequestRepository leave, CurrentUser currentUser, ActivityLog log, Clock clock) {
        this.shifts = shifts;
        this.employees = employees;
        this.teams = teams;
        this.leave = leave;
        this.currentUser = currentUser;
        this.log = log;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Shift> roster(Long teamId, Instant from, Instant to) {
        currentUser.memberOf(teamId);
        if (!to.isAfter(from) || Duration.between(from, to).toDays() > 62) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "the range must be positive and at most 62 days");
        }
        return shifts.findForTeam(teamId, from, to);
    }

    @Transactional
    public Shift create(Long teamId, ShiftInput in) {
        Employee actor = currentUser.managerOf(teamId);
        Team team = teams.findById(teamId).orElseThrow(() -> ApiException.notFound("team"));
        Shift shift = new Shift(team, in.position(), in.startsAt(), in.endsAt(), in.note());
        if (in.employeeId() != null) {
            shift.assign(checkedEmployee(team, in.employeeId(), shift.interval(), null));
        } else {
            requireValidTimes(team, shift.interval());
        }
        Shift saved = shifts.save(shift);
        log.record(teamId, actor, "shift_created", "%s added %s%s".formatted(actor.getName(),
                ActivityLog.describe(saved, team.zone()), forWhom(saved.getEmployee())));
        return saved;
    }

    @Transactional
    public Shift update(Long shiftId, int expectedVersion, ShiftInput in) {
        Shift shift = load(shiftId);
        Team team = shift.getTeam();
        Employee actor = currentUser.managerOf(team.getId());
        requireVersion(shift, expectedVersion);
        Interval next = new Interval(in.startsAt(), in.endsAt());
        Employee assignee = in.employeeId() == null ? null : checkedEmployee(team, in.employeeId(), next, shift.getId());
        if (assignee == null) {
            requireValidTimes(team, next);
        }
        Employee before = shift.getEmployee();
        String was = ActivityLog.describe(shift, team.zone());
        shift.reschedule(in.position(), in.startsAt(), in.endsAt(), in.note());
        shift.assign(assignee);
        String now = ActivityLog.describe(shift, team.zone());
        String who = Objects.equals(before == null ? null : before.getId(), assignee == null ? null : assignee.getId())
                ? forWhom(assignee)
                : " and gave it to %s".formatted(assignee == null ? "nobody (open shift)" : assignee.getName());
        log.record(team.getId(), actor, "shift_changed", was.equals(now)
                ? "%s changed %s%s".formatted(actor.getName(), now, who)
                : "%s moved %s to %s%s".formatted(actor.getName(), was.replaceFirst(" shift on ", " shift from "),
                        now.substring(now.indexOf(" on ") + 4), who));
        return shift;
    }

    @Transactional
    public void delete(Long shiftId, int expectedVersion) {
        Shift shift = load(shiftId);
        Employee actor = currentUser.managerOf(shift.getTeam().getId());
        requireVersion(shift, expectedVersion);
        log.record(shift.getTeam().getId(), actor, "shift_deleted", "%s removed %s%s".formatted(actor.getName(),
                ActivityLog.describe(shift, shift.getTeam().zone()), forWhom(shift.getEmployee())));
        shifts.delete(shift);
    }

    /** An employee takes an open shift for their own position, if every rule allows it. */
    @Transactional
    public Shift claim(Long shiftId) {
        Employee me = currentUser.get();
        Shift shift = load(shiftId);
        Team team = shift.getTeam();
        currentUser.memberOf(team.getId());
        if (shift.getEmployee() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "someone already has this shift");
        }
        if (!shift.getStartsAt().isAfter(clock.instant())) {
            throw new ApiException(HttpStatus.CONFLICT, "this shift has already started");
        }
        if (!shift.getPosition().equalsIgnoreCase(me.getPosition())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "this shift is for another position",
                    List.of(new Violation("wrong_position", "The shift is for %s; you work as %s."
                            .formatted(shift.getPosition(), me.getPosition()))));
        }
        shift.assign(checkedEmployee(team, me.getId(), shift.interval(), shift.getId()));
        log.record(team.getId(), me, "shift_claimed", "%s took the open %s".formatted(me.getName(),
                ActivityLog.describe(shift, team.zone()).substring(2).replaceFirst("^n ", "")));
        return shift;
    }

    /**
     * Copies one week's shifts into an empty week at the same wall-clock times. Each person keeps
     * their shift when every rule still allows it (leave or a busy week may not); otherwise the
     * shift goes in as an open shift and the result says why.
     */
    @Transactional
    public CopyResult copyWeek(Long teamId, LocalDate fromMonday, LocalDate toMonday) {
        Employee actor = currentUser.managerOf(teamId);
        // Locked, so two managers copying at once can't both find the week empty.
        Team team = teams.lockById(teamId).orElseThrow(() -> ApiException.notFound("team"));
        if (fromMonday.getDayOfWeek() != java.time.DayOfWeek.MONDAY || toMonday.getDayOfWeek() != java.time.DayOfWeek.MONDAY) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "weeks start on a Monday");
        }
        if (fromMonday.equals(toMonday)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "pick a different week to copy into");
        }
        ZoneId zone = team.zone();
        var target = shifts.findForTeam(teamId, toMonday.atStartOfDay(zone).toInstant(), toMonday.plusDays(7).atStartOfDay(zone).toInstant());
        if (!target.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "the week of %s already has %d shifts".formatted(toMonday, target.size()));
        }
        long days = java.time.temporal.ChronoUnit.DAYS.between(fromMonday, toMonday);
        var source = shifts.findForTeam(teamId, fromMonday.atStartOfDay(zone).toInstant(), fromMonday.plusDays(7).atStartOfDay(zone).toInstant());
        int assigned = 0;
        List<LeftOpen> leftOpen = new ArrayList<>();
        for (Shift s : source) {
            Instant start = s.getStartsAt().atZone(zone).plusDays(days).toInstant();
            Instant end = s.getEndsAt().atZone(zone).plusDays(days).toInstant();
            Shift copy = new Shift(team, s.getPosition(), start, end, s.getNote());
            Employee e = s.getEmployee();
            if (e != null && e.isActive()) {
                var problems = violations(team.policy(), employees.lockById(e.getId()).orElseThrow(), copy.interval(), null);
                if (problems.isEmpty()) {
                    copy.assign(e);
                    assigned++;
                } else {
                    leftOpen.add(new LeftOpen(e.getName(), ActivityLog.describe(copy, zone), problems));
                }
            }
            shifts.saveAndFlush(copy);
        }
        log.record(teamId, actor, "week_copied", "%s copied the week of %s into the week of %s: %d shifts, %d left open"
                .formatted(actor.getName(), WEEK.format(fromMonday), WEEK.format(toMonday), source.size(), source.size() - assigned));
        return new CopyResult(source.size(), assigned, leftOpen);
    }

    private static final java.time.format.DateTimeFormatter WEEK = java.time.format.DateTimeFormatter.ofPattern("d MMM");

    private static String forWhom(Employee e) {
        return e == null ? " as an open shift" : " for " + e.getName();
    }

    /** Runs the rules without saving, so the UI can warn before the manager presses save. */
    @Transactional(readOnly = true)
    public List<Violation> preview(Long teamId, Long employeeId, Instant startsAt, Instant endsAt, Long ignoreShiftId) {
        currentUser.managerOf(teamId);
        Team team = teams.findById(teamId).orElseThrow(() -> ApiException.notFound("team"));
        Employee employee = employees.findById(employeeId)
                .filter(e -> e.getTeam().getId().equals(teamId))
                .orElseThrow(() -> ApiException.notFound("employee"));
        return violations(team.policy(), employee, new Interval(startsAt, endsAt), ignoreShiftId);
    }

    /** Whether this person could take this open shift without breaking a rule (used to list only shifts they can take). */
    @Transactional(readOnly = true)
    public boolean fits(Employee employee, Shift shift) {
        return violations(employee.getTeam().policy(), employee, shift.interval(), shift.getId()).isEmpty();
    }

    private Employee checkedEmployee(Team team, Long employeeId, Interval interval, Long ignoreShiftId) {
        Employee employee = employees.lockById(employeeId)
                .filter(e -> e.getTeam().getId().equals(team.getId()) && e.isActive())
                .orElseThrow(() -> ApiException.notFound("employee on this team"));
        List<Violation> problems = violations(team.policy(), employee, interval, ignoreShiftId);
        if (!problems.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "%s can't take this shift".formatted(employee.getName()), problems);
        }
        return employee;
    }

    private List<Violation> violations(RosterPolicy policy, Employee employee, Interval interval, Long ignoreShiftId) {
        List<Interval> others = shifts
                .findForEmployee(employee.getId(), interval.start().minus(LOOKAROUND), interval.end().plus(LOOKAROUND))
                .stream()
                .filter(s -> !Objects.equals(s.getId(), ignoreShiftId))
                .map(Shift::interval)
                .toList();
        var firstDay = ZonedDateTime.ofInstant(interval.start(), policy.zone()).toLocalDate();
        var lastDay = ZonedDateTime.ofInstant(interval.end(), policy.zone()).toLocalDate();
        var approved = leave.findOverlapping(employee.getId(), List.of(LeaveStatus.APPROVED), firstDay, lastDay)
                .stream().map(l -> l.days()).toList();
        return RosterRules.check(interval, others, approved, policy);
    }

    private static void requireValidTimes(Team team, Interval interval) {
        var problems = RosterRules.check(interval, List.of(), List.of(), team.policy());
        if (!problems.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "the shift times are not valid", problems);
        }
    }

    private static void requireVersion(Shift shift, int expected) {
        if (shift.getVersion() != expected) {
            throw new ApiException(HttpStatus.CONFLICT, "the shift was changed by someone else; reload and try again");
        }
    }

    private Shift load(Long shiftId) {
        return shifts.findById(shiftId).orElseThrow(() -> ApiException.notFound("shift"));
    }
}
