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

    @Test
    void theDemoFortnightKeepsEveryRuleAndLeavesTwoGapsAWeek() throws Exception {
        insertEmployee(team, "Ana Lima", "ana@test.example", "EMPLOYEE", 25);
        insertEmployee(team, "Kwame Owusu", "kwame@test.example", "EMPLOYEE", 25);

        demo.reset();
        demo.reset(); // running it again replaces, it does not pile up

        assertThat(db.queryForObject("SELECT count(*) FROM shifts WHERE team_id = ?", Long.class, team)).isEqualTo(36);
        assertThat(db.queryForObject("SELECT count(*) FROM shifts WHERE employee_id IS NULL", Long.class)).isEqualTo(4);
        assertThat(db.queryForObject("SELECT count(*) FROM leave_requests WHERE status = 'PENDING'", Long.class)).isEqualTo(2);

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
                .andExpect(jsonPath("$.shifts.length()").value(18));
    }

    private static String iso(Object timestamp) {
        return ((java.sql.Timestamp) timestamp).toInstant().toString();
    }
}
