package com.rosterly.web;

import com.rosterly.domain.Employee;
import com.rosterly.domain.LeaveRequest;
import com.rosterly.domain.LeaveStatus;
import com.rosterly.domain.LeaveType;
import com.rosterly.domain.Role;
import com.rosterly.domain.Shift;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Request and response bodies. Entities never leave the service layer as JSON. */
public final class Dtos {
    private Dtos() {}

    public record TeamView(Long id, String name, String timeZone) {}

    public record MeView(Long id, String name, String email, Role role, TeamView team) {
        static MeView of(Employee e) {
            var t = e.getTeam();
            return new MeView(e.getId(), e.getName(), e.getEmail(), e.getRole(),
                    new TeamView(t.getId(), t.getName(), t.zone().getId()));
        }
    }

    public record EmployeeView(Long id, String name, Role role) {
        static EmployeeView of(Employee e) {
            return new EmployeeView(e.getId(), e.getName(), e.getRole());
        }
    }

    public record ShiftView(Long id, Long employeeId, String employeeName, String position, Instant startsAt,
            Instant endsAt, String note, int version) {
        static ShiftView of(Shift s) {
            var e = s.getEmployee();
            return new ShiftView(s.getId(), e == null ? null : e.getId(), e == null ? null : e.getName(),
                    s.getPosition(), s.getStartsAt(), s.getEndsAt(), s.getNote(), s.getVersion());
        }
    }

    public record ShiftBody(
            Long employeeId,
            @NotBlank @Size(max = 60) String position,
            @NotNull Instant startsAt,
            @NotNull Instant endsAt,
            @Size(max = 500) String note) {}

    public record CheckBody(@NotNull Long employeeId, @NotNull Instant startsAt, @NotNull Instant endsAt,
            Long shiftId) {}

    public record LeaveView(Long id, Long employeeId, String employeeName, LocalDate firstDay, LocalDate lastDay,
            LeaveType type, LeaveStatus status, String reason, String decisionNote, int version) {
        static LeaveView of(LeaveRequest l) {
            return new LeaveView(l.getId(), l.getEmployee().getId(), l.getEmployee().getName(), l.getFirstDay(),
                    l.getLastDay(), l.getType(), l.getStatus(), l.getReason(), l.getDecisionNote(), l.getVersion());
        }
    }

    public record LeaveBody(@NotNull LocalDate firstDay, @NotNull LocalDate lastDay, @NotNull LeaveType type,
            @Size(max = 500) String reason) {}

    public record DecisionBody(@Size(max = 500) String note, Boolean unassignShifts) {
        boolean unassign() {
            return Boolean.TRUE.equals(unassignShifts);
        }
    }

    public record RosterView(LocalDate from, LocalDate to, List<ShiftView> shifts, List<LeaveView> leave) {}
}
