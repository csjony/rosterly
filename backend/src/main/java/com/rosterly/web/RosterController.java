package com.rosterly.web;

import com.rosterly.rules.Violation;
import com.rosterly.service.ApiException;
import com.rosterly.service.CoverageService;
import com.rosterly.service.CoverageService.DayCoverage;
import com.rosterly.service.CurrentUser;
import com.rosterly.service.LeaveService;
import com.rosterly.service.ShiftService;
import com.rosterly.service.ShiftService.ShiftInput;
import com.rosterly.web.Dtos.CheckBody;
import com.rosterly.web.Dtos.EmployeeView;
import com.rosterly.web.Dtos.LeaveView;
import com.rosterly.web.Dtos.MeView;
import com.rosterly.web.Dtos.RosterView;
import com.rosterly.web.Dtos.ShiftBody;
import com.rosterly.web.Dtos.ShiftView;
import com.rosterly.domain.EmployeeRepository;
import com.rosterly.domain.TeamRepository;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class RosterController {

    private final ShiftService shifts;
    private final LeaveService leave;
    private final CoverageService coverage;
    private final CurrentUser currentUser;
    private final EmployeeRepository employees;
    private final TeamRepository teams;

    public RosterController(ShiftService shifts, LeaveService leave, CoverageService coverage,
            CurrentUser currentUser, EmployeeRepository employees, TeamRepository teams) {
        this.shifts = shifts;
        this.leave = leave;
        this.coverage = coverage;
        this.currentUser = currentUser;
        this.employees = employees;
        this.teams = teams;
    }

    @GetMapping("/me")
    public MeView me() {
        return MeView.of(currentUser.get());
    }

    @GetMapping("/teams/{teamId}/employees")
    public List<EmployeeView> employees(@PathVariable Long teamId) {
        currentUser.memberOf(teamId);
        return employees.findByTeamIdAndActiveTrueOrderByName(teamId).stream().map(EmployeeView::of).toList();
    }

    /**
     * Shifts and approved leave for a range of days in the team's time zone. Colleagues see who is
     * away; why (sick, unpaid, the reason given) is between that person and the manager.
     */
    @GetMapping("/teams/{teamId}/roster")
    public RosterView roster(@PathVariable Long teamId, @RequestParam LocalDate from,
            @RequestParam(defaultValue = "7") int days) {
        var me = currentUser.memberOf(teamId);
        var zone = me.getTeam().zone();
        LocalDate to = from.plusDays(days);
        var shiftViews = shifts.roster(teamId, from.atStartOfDay(zone).toInstant(), to.atStartOfDay(zone).toInstant())
                .stream().map(ShiftView::of).toList();
        var leaveViews = leave.approvedForTeam(teamId, from, to.minusDays(1)).stream()
                .map(l -> me.isManager() || l.getEmployee().getId().equals(me.getId()) ? LeaveView.of(l) : LeaveView.forColleagues(l))
                .toList();
        return new RosterView(from, to.minusDays(1), shiftViews, leaveViews);
    }

    @PostMapping("/teams/{teamId}/shifts")
    @ResponseStatus(HttpStatus.CREATED)
    public ShiftView create(@PathVariable Long teamId, @Valid @RequestBody ShiftBody body) {
        return ShiftView.of(shifts.create(teamId, input(body)));
    }

    @PostMapping("/teams/{teamId}/shifts/check")
    public List<Violation> check(@PathVariable Long teamId, @Valid @RequestBody CheckBody body) {
        return shifts.preview(teamId, body.employeeId(), body.startsAt(), body.endsAt(), body.shiftId());
    }

    /** Needs If-Match with the version the client last saw, so two managers can't overwrite each other. */
    @PutMapping("/shifts/{id}")
    public ResponseEntity<ShiftView> update(@PathVariable Long id,
            @RequestHeader(name = "If-Match", required = false) String ifMatch, @Valid @RequestBody ShiftBody body) {
        var saved = ShiftView.of(shifts.update(id, version(ifMatch), input(body)));
        return ResponseEntity.ok().eTag("\"" + saved.version() + "\"").body(saved);
    }

    @DeleteMapping("/shifts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @RequestHeader(name = "If-Match", required = false) String ifMatch) {
        shifts.delete(id, version(ifMatch));
    }

    @GetMapping("/teams/{teamId}/coverage")
    public List<DayCoverage> coverage(@PathVariable Long teamId, @RequestParam LocalDate week) {
        return coverage.week(teamId, week);
    }

    private static int version(String ifMatch) {
        if (ifMatch == null) {
            throw new ApiException(HttpStatus.PRECONDITION_REQUIRED, "send If-Match with the shift's version");
        }
        try {
            return Integer.parseInt(ifMatch.replace("\"", "").replace("W/", "").trim());
        } catch (NumberFormatException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "If-Match must be the shift's version number");
        }
    }

    private static ShiftInput input(ShiftBody b) {
        return new ShiftInput(b.employeeId(), b.position().trim(), b.startsAt(), b.endsAt(), b.note());
    }
}
