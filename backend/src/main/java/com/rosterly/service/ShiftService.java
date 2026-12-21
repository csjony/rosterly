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
import java.time.Duration;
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

    private final ShiftRepository shifts;
    private final EmployeeRepository employees;
    private final TeamRepository teams;
    private final LeaveRequestRepository leave;
    private final CurrentUser currentUser;

    public ShiftService(ShiftRepository shifts, EmployeeRepository employees, TeamRepository teams,
            LeaveRequestRepository leave, CurrentUser currentUser) {
        this.shifts = shifts;
        this.employees = employees;
        this.teams = teams;
        this.leave = leave;
        this.currentUser = currentUser;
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
        currentUser.managerOf(teamId);
        Team team = teams.findById(teamId).orElseThrow(() -> ApiException.notFound("team"));
        Shift shift = new Shift(team, in.position(), in.startsAt(), in.endsAt(), in.note());
        if (in.employeeId() != null) {
            shift.assign(checkedEmployee(team, in.employeeId(), shift.interval(), null));
        } else {
            requireValidTimes(team, shift.interval());
        }
        return shifts.save(shift);
    }

    @Transactional
    public Shift update(Long shiftId, int expectedVersion, ShiftInput in) {
        Shift shift = load(shiftId);
        Team team = shift.getTeam();
        currentUser.managerOf(team.getId());
        if (shift.getVersion() != expectedVersion) {
            throw new ApiException(HttpStatus.CONFLICT, "the shift was changed by someone else; reload and try again");
        }
        Interval next = new Interval(in.startsAt(), in.endsAt());
        Employee assignee = in.employeeId() == null ? null : checkedEmployee(team, in.employeeId(), next, shift.getId());
        if (assignee == null) {
            requireValidTimes(team, next);
        }
        shift.reschedule(in.position(), in.startsAt(), in.endsAt(), in.note());
        shift.assign(assignee);
        return shift;
    }

    @Transactional
    public void delete(Long shiftId) {
        Shift shift = load(shiftId);
        currentUser.managerOf(shift.getTeam().getId());
        shifts.delete(shift);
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

    private Shift load(Long shiftId) {
        return shifts.findById(shiftId).orElseThrow(() -> ApiException.notFound("shift"));
    }
}
