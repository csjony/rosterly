package com.rosterly.web;

import com.rosterly.service.LeaveService;
import com.rosterly.service.LeaveService.Balance;
import com.rosterly.web.Dtos.DecisionBody;
import com.rosterly.web.Dtos.LeaveBody;
import com.rosterly.web.Dtos.LeaveView;
import com.rosterly.web.Dtos.PendingLeaveView;
import com.rosterly.web.Dtos.ShiftView;
import jakarta.validation.Valid;
import java.time.Year;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class LeaveController {

    private final LeaveService leave;

    public LeaveController(LeaveService leave) {
        this.leave = leave;
    }

    @PostMapping("/leave")
    @ResponseStatus(HttpStatus.CREATED)
    public LeaveView request(@Valid @RequestBody LeaveBody body) {
        return LeaveView.of(leave.request(body.firstDay(), body.lastDay(), body.type(), body.reason()));
    }

    @GetMapping("/leave/mine")
    public List<LeaveView> mine() {
        return leave.mine().stream().map(LeaveView::of).toList();
    }

    @GetMapping("/leave/balance")
    public Balance balance(@RequestParam(required = false) Integer year) {
        return leave.myBalance(year == null ? Year.now().getValue() : year);
    }

    /** Requests waiting for a decision, each with the shifts that approving it would leave empty. */
    @GetMapping("/teams/{teamId}/leave/pending")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public List<PendingLeaveView> pending(@PathVariable Long teamId) {
        return leave.pending(teamId).stream().map(l -> new PendingLeaveView(LeaveView.of(l),
                com.rosterly.rules.RosterRules.workingDays(l.getFirstDay(), l.getLastDay()),
                leave.balanceOf(l).remaining(),
                leave.clashingShifts(l).stream().map(ShiftView::of).toList())).toList();
    }

    @PostMapping("/leave/{id}/approve")
    public LeaveView approve(@PathVariable Long id, @Valid @RequestBody(required = false) DecisionBody body) {
        var b = body == null ? new DecisionBody(null, null) : body;
        return LeaveView.of(leave.approve(id, b.note(), b.unassign()));
    }

    @PostMapping("/leave/{id}/reject")
    public LeaveView reject(@PathVariable Long id, @Valid @RequestBody DecisionBody body) {
        return LeaveView.of(leave.reject(id, body.note()));
    }

    @PostMapping("/leave/{id}/cancel")
    public LeaveView cancel(@PathVariable Long id) {
        return LeaveView.of(leave.cancel(id));
    }
}
