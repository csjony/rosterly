package com.rosterly.service;

import com.rosterly.domain.Employee;
import com.rosterly.domain.EmployeeRepository;
import com.rosterly.domain.Role;
import com.rosterly.domain.Shift;
import com.rosterly.domain.ShiftRepository;
import com.rosterly.domain.Team;
import com.rosterly.domain.TeamRepository;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Hours and cost per person for a week, against what each person is contracted for. */
@Service
public class PlanningService {

    public record PersonHours(Long id, String name, String position, int contractMinutes, int scheduledMinutes,
            int shifts, long costCents) {}

    public record WeekHours(LocalDate week, List<PersonHours> people, int scheduledMinutes, int contractMinutes,
            int openShifts, int openMinutes, long costCents, String currency) {}

    private final ShiftRepository shifts;
    private final EmployeeRepository employees;
    private final TeamRepository teams;
    private final CurrentUser currentUser;

    public PlanningService(ShiftRepository shifts, EmployeeRepository employees, TeamRepository teams, CurrentUser currentUser) {
        this.shifts = shifts;
        this.employees = employees;
        this.teams = teams;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public WeekHours week(Long teamId, LocalDate anyDay) {
        currentUser.managerOf(teamId);
        Team team = teams.findById(teamId).orElseThrow(() -> ApiException.notFound("team"));
        ZoneId zone = team.zone();
        LocalDate monday = anyDay.with(DayOfWeek.MONDAY);
        List<Shift> week = shifts.findForTeam(teamId, monday.atStartOfDay(zone).toInstant(), monday.plusDays(7).atStartOfDay(zone).toInstant());

        Map<Long, int[]> byPerson = new HashMap<>(); // minutes, shifts
        int openShifts = 0;
        int openMinutes = 0;
        for (Shift s : week) {
            int minutes = (int) Duration.between(s.getStartsAt(), s.getEndsAt()).toMinutes();
            if (s.getEmployee() == null) {
                openShifts++;
                openMinutes += minutes;
            } else {
                int[] acc = byPerson.computeIfAbsent(s.getEmployee().getId(), k -> new int[2]);
                acc[0] += minutes;
                acc[1]++;
            }
        }

        List<PersonHours> people = new ArrayList<>();
        int scheduled = 0;
        int contract = 0;
        long cost = 0;
        for (Employee e : employees.findByTeamIdAndActiveTrueOrderByName(teamId)) {
            if (e.getRole() == Role.MANAGER && !byPerson.containsKey(e.getId())) {
                continue;
            }
            int[] acc = byPerson.getOrDefault(e.getId(), new int[2]);
            long c = Math.round(acc[0] * e.getHourlyRateCents() / 60.0);
            people.add(new PersonHours(e.getId(), e.getName(), e.getPosition(), e.getContractMinutes(), acc[0], acc[1], c));
            scheduled += acc[0];
            contract += e.getContractMinutes();
            cost += c;
        }
        return new WeekHours(monday, people, scheduled, contract, openShifts, openMinutes, cost, team.getCurrency());
    }
}
