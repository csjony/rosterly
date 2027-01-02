package com.rosterly.service;

import com.rosterly.domain.Employee;
import com.rosterly.domain.EmployeeRepository;
import com.rosterly.domain.LeaveRequest;
import com.rosterly.domain.LeaveRequestRepository;
import com.rosterly.domain.LeaveStatus;
import com.rosterly.domain.LeaveType;
import com.rosterly.domain.Shift;
import com.rosterly.domain.ShiftRepository;
import com.rosterly.rules.RosterRules;
import com.rosterly.rules.Violation;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LeaveService {

    public static final String SHIFT_CONFLICT = "shift_conflict";

    public record Balance(int year, int allowance, int taken, int pending, int remaining) {}

    private static final List<LeaveStatus> ACTIVE = List.of(LeaveStatus.PENDING, LeaveStatus.APPROVED);

    private final LeaveRequestRepository requests;
    private final ShiftRepository shifts;
    private final CurrentUser currentUser;
    private final Clock clock;
    private final ActivityLog log;
    private final EmployeeRepository employees;
    private final ClosedDays closedDays;

    public LeaveService(LeaveRequestRepository requests, ShiftRepository shifts, CurrentUser currentUser, Clock clock,
            ActivityLog log, EmployeeRepository employees, ClosedDays closedDays) {
        this.requests = requests;
        this.shifts = shifts;
        this.currentUser = currentUser;
        this.clock = clock;
        this.log = log;
        this.employees = employees;
        this.closedDays = closedDays;
    }

    /** The shifts a person has on the days of a leave request: what approving it would leave empty. */
    @Transactional(readOnly = true)
    public List<Shift> clashingShifts(LeaveRequest req) {
        ZoneId zone = req.getEmployee().getTeam().zone();
        return shifts.findForEmployee(req.getEmployee().getId(),
                req.getFirstDay().atStartOfDay(zone).toInstant(),
                req.getLastDay().plusDays(1).atStartOfDay(zone).toInstant());
    }

    @Transactional(readOnly = true)
    public Balance balanceOf(LeaveRequest req) {
        return balance(req.getEmployee(), req.getFirstDay().getYear());
    }

    private static String span(LeaveRequest r) {
        var f = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM");
        return r.getFirstDay().equals(r.getLastDay()) ? "on " + f.format(r.getFirstDay())
                : "from %s to %s".formatted(f.format(r.getFirstDay()), f.format(r.getLastDay()));
    }

    public int workingDays(LeaveRequest r) {
        return workingDays(r.getEmployee(), r.getFirstDay(), r.getLastDay());
    }

    private int workingDays(Employee e, LocalDate first, LocalDate last) {
        return RosterRules.workingDays(first, last, closedDays.between(e.getTeam().getId(), first, last));
    }

    /** Takes the lock every change to this person's schedule takes, so leave and shifts can't pass each other. */
    private void lockSchedule(Employee e) {
        employees.lockById(e.getId()).orElseThrow(() -> ApiException.notFound("employee"));
    }

    @Transactional
    public LeaveRequest request(LocalDate first, LocalDate last, LeaveType type, String reason) {
        Employee me = currentUser.get();
        LocalDate today = LocalDate.now(clock.withZone(me.getTeam().zone()));
        if (last.isBefore(first)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "the last day is before the first day");
        }
        if (type != LeaveType.SICK && first.isBefore(today)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "only sick leave can start in the past");
        }
        if (last.isAfter(today.plusYears(1))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "leave can be requested at most a year ahead");
        }
        // Two requests sent at once wait for each other here, so they can't spend the same days twice.
        lockSchedule(me);
        if (!requests.findOverlapping(me.getId(), ACTIVE, first, last).isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "you already have leave requested on some of these days");
        }
        if (type.countsAgainstAllowance()) {
            for (int year = first.getYear(); year <= last.getYear(); year++) {
                Balance balance = balance(me, year);
                int wanted = workingDays(me, max(first, LocalDate.of(year, 1, 1)), min(last, LocalDate.of(year, 12, 31)));
                if (wanted > balance.remaining()) {
                    throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT,
                            "this needs %d days of %d allowance, and %d are left"
                                    .formatted(wanted, year, balance.remaining()));
                }
            }
        }
        LeaveRequest saved = requests.save(new LeaveRequest(me, first, last, type, reason));
        log.record(me.getTeam().getId(), me, "leave_requested", "%s asked for leave %s".formatted(me.getName(), span(saved)));
        return saved;
    }

    @Transactional
    public LeaveRequest approve(Long id, String note, boolean unassignShifts) {
        LeaveRequest req = load(id);
        Employee manager = currentUser.managerOf(req.getEmployee().getTeam().getId());
        requirePending(req);
        // Without the lock, a shift given out while this is being approved would stay with someone who is away.
        lockSchedule(req.getEmployee());
        ZoneId zone = req.getEmployee().getTeam().zone();
        List<Shift> clashing = shifts.findForEmployee(req.getEmployee().getId(),
                req.getFirstDay().atStartOfDay(zone).toInstant(),
                req.getLastDay().plusDays(1).atStartOfDay(zone).toInstant());
        if (!clashing.isEmpty() && !unassignShifts) {
            var conflicts = clashing.stream()
                    .map(s -> new Violation(SHIFT_CONFLICT, "Shift %d (%s) starts %s".formatted(
                            s.getId(), s.getPosition(), s.getStartsAt().atZone(zone).toLocalDateTime())))
                    .toList();
            throw new ApiException(HttpStatus.CONFLICT,
                    "%s has %d shift(s) in this period; approve with unassignShifts=true to open them up"
                            .formatted(req.getEmployee().getName(), clashing.size()),
                    conflicts);
        }
        clashing.forEach(s -> s.assign(null));
        req.decide(LeaveStatus.APPROVED, manager, note, clock.instant());
        log.record(manager.getTeam().getId(), manager, "leave_approved", "%s approved %s's leave %s%s".formatted(manager.getName(),
                req.getEmployee().getName(), span(req),
                clashing.isEmpty() ? "" : "; %d shift%s became open".formatted(clashing.size(), clashing.size() == 1 ? "" : "s")));
        return req;
    }

    @Transactional
    public LeaveRequest reject(Long id, String note) {
        LeaveRequest req = load(id);
        Employee manager = currentUser.managerOf(req.getEmployee().getTeam().getId());
        requirePending(req);
        if (note == null || note.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "say why the request is rejected");
        }
        req.decide(LeaveStatus.REJECTED, manager, note, clock.instant());
        log.record(manager.getTeam().getId(), manager, "leave_rejected", "%s turned down %s's leave %s".formatted(manager.getName(),
                req.getEmployee().getName(), span(req)));
        return req;
    }

    @Transactional
    public LeaveRequest cancel(Long id) {
        LeaveRequest req = load(id);
        Employee me = currentUser.get();
        if (!req.getEmployee().getId().equals(me.getId())) {
            throw ApiException.forbidden("you can only cancel your own leave");
        }
        LocalDate today = LocalDate.now(clock.withZone(me.getTeam().zone()));
        boolean cancellable = req.getStatus() == LeaveStatus.PENDING
                || (req.getStatus() == LeaveStatus.APPROVED && req.getFirstDay().isAfter(today));
        if (!cancellable) {
            throw new ApiException(HttpStatus.CONFLICT, "this leave can no longer be cancelled");
        }
        req.cancel();
        log.record(me.getTeam().getId(), me, "leave_cancelled", "%s cancelled their leave %s".formatted(me.getName(), span(req)));
        return req;
    }

    @Transactional(readOnly = true)
    public List<LeaveRequest> mine() {
        return requests.findByEmployeeIdOrderByFirstDayDesc(currentUser.get().getId());
    }

    @Transactional(readOnly = true)
    public List<LeaveRequest> pending(Long teamId) {
        currentUser.managerOf(teamId);
        return requests.findByTeamAndStatus(teamId, LeaveStatus.PENDING);
    }

    @Transactional(readOnly = true)
    public List<LeaveRequest> approvedForTeam(Long teamId, LocalDate first, LocalDate last) {
        currentUser.memberOf(teamId);
        return requests.findForTeam(teamId, List.of(LeaveStatus.APPROVED), first, last);
    }

    @Transactional(readOnly = true)
    public Balance myBalance(int year) {
        return balance(currentUser.get(), year);
    }

    private Balance balance(Employee employee, int year) {
        if (year < 2000 || year > 2100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "pick a year between 2000 and 2100");
        }
        LocalDate jan1 = LocalDate.of(year, 1, 1);
        LocalDate dec31 = LocalDate.of(year, 12, 31);
        int taken = 0;
        int pending = 0;
        for (LeaveRequest r : requests.findOverlapping(employee.getId(), ACTIVE, jan1, dec31)) {
            if (!r.getType().countsAgainstAllowance()) {
                continue;
            }
            int days = workingDays(employee, max(r.getFirstDay(), jan1), min(r.getLastDay(), dec31));
            if (r.getStatus() == LeaveStatus.APPROVED) {
                taken += days;
            } else {
                pending += days;
            }
        }
        int allowance = employee.getAnnualLeaveDays();
        return new Balance(year, allowance, taken, pending, allowance - taken - pending);
    }

    private static void requirePending(LeaveRequest req) {
        if (req.getStatus() != LeaveStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "this request was already " + req.getStatus().name().toLowerCase());
        }
    }

    private LeaveRequest load(Long id) {
        return requests.findWithEmployee(id).orElseThrow(() -> ApiException.notFound("leave request"));
    }

    private static LocalDate max(LocalDate a, LocalDate b) { return a.isAfter(b) ? a : b; }
    private static LocalDate min(LocalDate a, LocalDate b) { return a.isBefore(b) ? a : b; }
}
