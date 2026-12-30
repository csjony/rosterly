package com.rosterly.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rosterly.demo.DemoData;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

class DemoDataTest extends ApiTestBase {

    @Autowired
    DemoData demo;

    private void person(String name, String email, String position, int contractMinutes) {
        db.update("""
                INSERT INTO employees (team_id, name, email, role, position, contract_minutes)
                VALUES (?, ?, ?, 'EMPLOYEE', ?, ?)""", team, name, email, position, contractMinutes);
    }

    @Test
    void theDemoMonthKeepsEveryRuleAndFitsPeopleToTheirJobAndContract() throws Exception {
        person("Ana Lima", "ana@test.example", "reception", 1800);
        person("Leo Martin", "leo@test.example", "reception", 2250);
        person("Kwame Owusu", "kwame@test.example", "nurse", 2250);
        person("Hannah Kim", "hannah@test.example", "nurse", 1800);
        person("Dr James Okafor", "james@test.example", "doctor", 2550);
        person("Dr Mei Chen", "mei@test.example", "doctor", 2040);
        person("Ben Carter", "ben@test.example", "assistant", 2250);

        demo.reset();
        demo.reset(); // running it again replaces, it does not pile up

        // Three weeks: 8 slots on each of 15 weekdays and 3 on each of 3 Saturdays, less the two bank holidays
        // when the clinic is closed (Mon 28 Dec, Fri 1 Jan). The week after is empty.
        assertThat(db.queryForObject("SELECT count(*) FROM shifts WHERE team_id = ?", Long.class, team)).isEqualTo(113);
        assertThat(db.queryForObject("SELECT count(*) FROM shifts WHERE (starts_at AT TIME ZONE 'Europe/London')::date IN ('2026-12-28', '2027-01-01')", Long.class)).isZero();
        assertThat(db.queryForObject("SELECT count(*) FROM closed_days WHERE closed_on IN ('2026-12-28', '2027-01-01')", Long.class)).isEqualTo(2);
        assertThat(db.queryForObject("SELECT count(*) FROM shifts WHERE starts_at >= '2027-01-18'", Long.class)).isZero();
        assertThat(db.queryForObject("SELECT count(*) FROM leave_requests WHERE status = 'PENDING'", Long.class)).isEqualTo(3);
        assertThat(db.queryForObject("SELECT count(*) FROM roster_events WHERE team_id = ?", Long.class, team)).isGreaterThan(4);

        // Everyone works their own job, and nobody is booked much past their contract in any week.
        assertThat(db.queryForObject("""
                SELECT count(*) FROM shifts s JOIN employees e ON e.id = s.employee_id WHERE s.position <> e.position""", Long.class)).isZero();
        assertThat(db.queryForList("""
                SELECT e.id FROM shifts s JOIN employees e ON e.id = s.employee_id
                GROUP BY e.id, e.contract_minutes, date_trunc('week', s.starts_at AT TIME ZONE 'Europe/London')
                HAVING sum(extract(epoch FROM s.ends_at - s.starts_at) / 60) > e.contract_minutes + 30""")).isEmpty();

        // Someone is off sick today, and their shift is open for cover.
        assertThat(db.queryForObject("SELECT count(*) FROM leave_requests WHERE type = 'SICK' AND status = 'APPROVED' AND first_day = '2027-01-04'", Long.class)).isEqualTo(1);

        // Every assigned shift passes the same checks the app runs before saving one.
        for (Map<String, Object> s : db.queryForList(
                "SELECT id, employee_id, starts_at, ends_at FROM shifts WHERE employee_id IS NOT NULL")) {
            String body = """
                    {"employeeId": %s, "startsAt": "%s", "endsAt": "%s", "shiftId": %s}"""
                    .formatted(s.get("employee_id"), iso(s.get("starts_at")), iso(s.get("ends_at")), s.get("id"));
            mvc.perform(post("/api/teams/{t}/shifts/check", team).with(as(MANAGER))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk())
                    .andExpect(content().json("[]"));
        }

        mvc.perform(get("/api/teams/{t}/roster", team).with(as(MANAGER)).param("from", "2027-01-04"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shifts.length()").value(43));
    }

    private static String iso(Object timestamp) {
        return ((java.sql.Timestamp) timestamp).toInstant().toString();
    }
}
