package com.rosterly.web;

import com.rosterly.domain.LeaveRequestRepository;
import com.rosterly.domain.LeaveStatus;
import com.rosterly.domain.Shift;
import com.rosterly.domain.ShiftRepository;
import com.rosterly.domain.TeamRepository;
import com.rosterly.service.ActivityLog;
import com.rosterly.service.ApiException;
import com.rosterly.service.CoverageService;
import com.rosterly.service.CoverageService.DayCoverage;
import com.rosterly.service.CurrentUser;
import com.rosterly.service.LeaveService;
import com.rosterly.service.LeaveService.Balance;
import com.rosterly.service.PlanningService;
import com.rosterly.service.PlanningService.WeekHours;
import com.rosterly.service.ShiftService;
import com.rosterly.service.ShiftService.CopyResult;
import com.rosterly.web.Dtos.CopyBody;
import com.rosterly.web.Dtos.LeaveView;
import com.rosterly.web.Dtos.ShiftView;
import jakarta.validation.Valid;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The views that plan ahead: the manager's day, an employee's own view, hours, activity. */
@RestController
@RequestMapping("/api")
public class PlanningController {

    public record Dashboard(Instant now, LocalDate date, List<ShiftView> onNow, List<ShiftView> today,
            List<ShiftView> openShifts, List<DayCoverage> shortDays, int pendingLeave, List<LeaveView> onLeave,
            WeekHours hours, List<ActivityLog.Entry> activity) {}

    public record MyOverview(Instant now, List<ShiftView> myShifts, List<ShiftView> openForMe, int weekMinutes,
            int contractMinutes, Balance balance, List<LeaveView> upcomingLeave, List<ShiftView> teamToday) {}

    private static final Duration AHEAD = Duration.ofDays(14);

    private final ShiftService shifts;
    private final ShiftRepository shiftRepo;
    private final LeaveService leave;
    private final LeaveRequestRepository leaveRepo;
    private final CoverageService coverage;
    private final PlanningService planning;
    private final ActivityLog log;
    private final CurrentUser currentUser;
    private final TeamRepository teams;
    private final Clock clock;

    public PlanningController(ShiftService shifts, ShiftRepository shiftRepo, LeaveService leave,
            LeaveRequestRepository leaveRepo, CoverageService coverage, PlanningService planning, ActivityLog log,
            CurrentUser currentUser, TeamRepository teams, Clock clock) {
        this.shifts = shifts;
        this.shiftRepo = shiftRepo;
        this.leave = leave;
        this.leaveRepo = leaveRepo;
        this.coverage = coverage;
        this.planning = planning;
        this.log = log;
        this.currentUser = currentUser;
        this.teams = teams;
        this.clock = clock;
    }

    @GetMapping("/teams/{teamId}/dashboard")
    @Transactional(readOnly = true)
    public Dashboard dashboard(@PathVariable Long teamId) {
        currentUser.managerOf(teamId);
        var zone = teams.findById(teamId).orElseThrow(() -> ApiException.notFound("team")).zone();
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, zone);
        var todays = shiftRepo.findForTeam(teamId, today.atStartOfDay(zone).toInstant(), today.plusDays(1).atStartOfDay(zone).toInstant());
        var ahead = shiftRepo.findForTeam(teamId, now, now.plus(AHEAD));
        List<DayCoverage> shortDays = Stream.concat(coverage.week(teamId, today).stream(), coverage.week(teamId, today.plusWeeks(1)).stream())
                .filter(d -> !d.date().isBefore(today) && !d.covered())
                .toList();
        return new Dashboard(now, today,
                todays.stream().filter(s -> s.getEmployee() != null && !s.getStartsAt().isAfter(now) && s.getEndsAt().isAfter(now)).map(ShiftView::of).toList(),
                todays.stream().map(ShiftView::of).toList(),
                ahead.stream().filter(s -> s.getEmployee() == null).map(ShiftView::of).toList(),
                shortDays,
                leaveRepo.findByTeamAndStatus(teamId, LeaveStatus.PENDING).size(),
                leaveRepo.findForTeam(teamId, List.of(LeaveStatus.APPROVED), today, today.plusDays(13)).stream().map(LeaveView::of).toList(),
                planning.week(teamId, today),
                log.recent(teamId, 12));
    }

    /** What one person needs: their next shifts, open shifts they could take, hours and leave. */
    @GetMapping("/me/overview")
    @Transactional(readOnly = true)
    public MyOverview myOverview() {
        var me = currentUser.get();
        var zone = me.getTeam().zone();
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, zone);
        LocalDate monday = today.with(DayOfWeek.MONDAY);
        var mine = shiftRepo.findForEmployee(me.getId(), today.atStartOfDay(zone).toInstant(), now.plus(AHEAD));
        int weekMinutes = (int) shiftRepo.findForEmployee(me.getId(), monday.atStartOfDay(zone).toInstant(), monday.plusDays(7).atStartOfDay(zone).toInstant())
                .stream().mapToLong(s -> Duration.between(s.getStartsAt(), s.getEndsAt()).toMinutes()).sum();
        var open = shiftRepo.findForTeam(me.getTeam().getId(), now, now.plus(AHEAD)).stream()
                .filter(s -> s.getEmployee() == null && s.getPosition().equalsIgnoreCase(me.getPosition()))
                .filter(s -> shifts.fits(me, s))
                .map(ShiftView::of).toList();
        var upcoming = leaveRepo.findByEmployeeIdOrderByFirstDayDesc(me.getId()).stream()
                .filter(l -> !l.getLastDay().isBefore(today) && (l.getStatus() == LeaveStatus.APPROVED || l.getStatus() == LeaveStatus.PENDING))
                .map(LeaveView::of).toList().reversed();
        var teamToday = shiftRepo.findForTeam(me.getTeam().getId(), today.atStartOfDay(zone).toInstant(), today.plusDays(1).atStartOfDay(zone).toInstant())
                .stream().filter(s -> s.getEmployee() != null).map(ShiftView::of).toList();
        return new MyOverview(now, mine.stream().map(ShiftView::of).toList(), open, weekMinutes, me.getContractMinutes(),
                leave.myBalance(today.getYear()), upcoming, teamToday);
    }

    @GetMapping("/teams/{teamId}/hours")
    public WeekHours hours(@PathVariable Long teamId, @RequestParam LocalDate week) {
        return planning.week(teamId, week);
    }

    @GetMapping("/teams/{teamId}/activity")
    public List<ActivityLog.Entry> activity(@PathVariable Long teamId, @RequestParam(defaultValue = "50") int limit) {
        currentUser.memberOf(teamId);
        return log.recent(teamId, limit);
    }

    @PostMapping("/teams/{teamId}/roster/copy")
    public CopyResult copy(@PathVariable Long teamId, @Valid @RequestBody CopyBody body) {
        return shifts.copyWeek(teamId, body.from(), body.to());
    }

    @PostMapping("/shifts/{id}/claim")
    public ShiftView claim(@PathVariable Long id) {
        Shift s = shifts.claim(id);
        return ShiftView.of(s);
    }
}
