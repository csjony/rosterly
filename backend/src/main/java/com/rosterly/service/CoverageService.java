package com.rosterly.service;

import com.rosterly.domain.CoverageRule;
import com.rosterly.domain.CoverageRuleRepository;
import com.rosterly.domain.Shift;
import com.rosterly.domain.ShiftRepository;
import com.rosterly.domain.Team;
import com.rosterly.domain.TeamRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Compares each day's staffing with what the team needs, by position. A closed day needs nobody. */
@Service
public class CoverageService {

    public record PositionCoverage(String position, int required, int assigned, int open, int gap) {}

    public record DayCoverage(LocalDate date, List<PositionCoverage> positions, boolean covered) {}

    private final CoverageRuleRepository rules;
    private final ShiftRepository shifts;
    private final TeamRepository teams;
    private final CurrentUser currentUser;
    private final JdbcTemplate db;

    public CoverageService(CoverageRuleRepository rules, ShiftRepository shifts, TeamRepository teams,
            CurrentUser currentUser, JdbcTemplate db) {
        this.rules = rules;
        this.shifts = shifts;
        this.teams = teams;
        this.currentUser = currentUser;
        this.db = db;
    }

    @Transactional(readOnly = true)
    public List<DayCoverage> week(Long teamId, LocalDate anyDayInWeek) {
        currentUser.memberOf(teamId);
        Team team = teams.findById(teamId).orElseThrow(() -> ApiException.notFound("team"));
        ZoneId zone = team.zone();
        LocalDate monday = anyDayInWeek.with(DayOfWeek.MONDAY);
        List<Shift> weekShifts = shifts.findForTeam(teamId, monday.atStartOfDay(zone).toInstant(),
                monday.plusDays(7).atStartOfDay(zone).toInstant());
        Map<Integer, List<CoverageRule>> byDay = rules.findByTeamId(teamId).stream()
                .collect(Collectors.groupingBy(CoverageRule::getDayOfWeek));
        Set<LocalDate> closed = Set.copyOf(db.queryForList(
                "SELECT closed_on FROM closed_days WHERE team_id = ? AND closed_on BETWEEN ? AND ?",
                LocalDate.class, teamId, monday, monday.plusDays(6)));

        List<DayCoverage> out = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate date = monday.plusDays(i);
            List<Shift> today = weekShifts.stream()
                    .filter(s -> s.getStartsAt().atZone(zone).toLocalDate().equals(date))
                    .toList();
            Map<String, Integer> required = new TreeMap<>();
            for (CoverageRule r : closed.contains(date) ? List.<CoverageRule>of()
                    : byDay.getOrDefault(date.getDayOfWeek().getValue(), List.of())) {
                required.merge(r.getPosition(), r.getHeadcount(), Integer::sum);
            }
            today.forEach(s -> required.putIfAbsent(s.getPosition(), 0));

            List<PositionCoverage> positions = new ArrayList<>();
            for (var entry : required.entrySet()) {
                String position = entry.getKey();
                var forPosition = today.stream().filter(s -> s.getPosition().equals(position)).toList();
                int assigned = (int) forPosition.stream().map(Shift::getEmployee).filter(Objects::nonNull)
                        .map(e -> e.getId()).distinct().count();
                int open = (int) forPosition.stream().filter(s -> s.getEmployee() == null).count();
                positions.add(new PositionCoverage(position, entry.getValue(), assigned, open,
                        Math.max(0, entry.getValue() - assigned)));
            }
            out.add(new DayCoverage(date, positions, positions.stream().allMatch(p -> p.gap() == 0)));
        }
        return out;
    }
}
