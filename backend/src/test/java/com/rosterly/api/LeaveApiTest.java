package com.rosterly.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class LeaveApiTest extends ApiTestBase {

    private ResultActions requestLeave(String who, String first, String last, String type) throws Exception {
        return mvc.perform(post("/api/leave").with(as(who)).contentType(MediaType.APPLICATION_JSON).content("""
                {"firstDay": "%s", "lastDay": "%s", "type": "%s", "reason": "family visit"}"""
                .formatted(first, last, type)));
    }

    private long id(ResultActions result) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll(".*?\"id\":(\\d+).*", "$1"));
    }

    @Test
    void requestAndApprove() throws Exception {
        long id = id(requestLeave(PRIYA, "2027-02-01", "2027-02-05", "ANNUAL").andExpect(status().isCreated()));
        mvc.perform(get("/api/leave/balance").param("year", "2027").with(as(PRIYA)))
                .andExpect(jsonPath("$.pending").value(5))
                .andExpect(jsonPath("$.remaining").value(20));
        mvc.perform(get("/api/teams/{t}/leave/pending", team).with(as(PRIYA))).andExpect(status().isForbidden());
        mvc.perform(get("/api/teams/{t}/leave/pending", team).with(as(MANAGER)))
                .andExpect(jsonPath("$[0].leave.employeeName").value("Priya Nair"))
                .andExpect(jsonPath("$[0].workingDays").value(5));
        mvc.perform(post("/api/leave/{id}/approve", id).with(as(MANAGER)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\": \"enjoy\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        mvc.perform(get("/api/leave/balance").param("year", "2027").with(as(PRIYA)))
                .andExpect(jsonPath("$.taken").value(5))
                .andExpect(jsonPath("$.pending").value(0));
        mvc.perform(post("/api/leave/{id}/approve", id).with(as(MANAGER))).andExpect(status().isConflict());
    }

    @Test
    void allowanceAndOverlapAreChecked() throws Exception {
        // Tom has 3 days a year; Mon to Fri is 5 working days.
        requestLeave(TOM, "2027-02-01", "2027-02-05", "ANNUAL")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("this needs 5 days of 2027 allowance, and 3 are left"));
        // Fri to Mon is 2 working days, fine; sick leave never uses the allowance.
        requestLeave(TOM, "2027-02-05", "2027-02-08", "ANNUAL").andExpect(status().isCreated());
        requestLeave(TOM, "2027-02-08", "2027-02-09", "SICK").andExpect(status().isConflict());
        requestLeave(TOM, "2027-03-01", "2027-03-12", "SICK").andExpect(status().isCreated());
        requestLeave(TOM, "2026-12-01", "2026-12-02", "ANNUAL").andExpect(status().isBadRequest());
    }

    @Test
    void approvingOverShiftsNeedsAnExplicitChoice() throws Exception {
        long shift = db.queryForObject("""
                INSERT INTO shifts (team_id, employee_id, position, starts_at, ends_at)
                VALUES (?, ?, 'reception', '2027-02-02 09:00Z', '2027-02-02 17:00Z') RETURNING id""",
                Long.class, team, priya);
        long id = id(requestLeave(PRIYA, "2027-02-01", "2027-02-03", "ANNUAL"));

        mvc.perform(post("/api/leave/{id}/approve", id).with(as(MANAGER)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.violations[0].code").value("shift_conflict"));
        mvc.perform(post("/api/leave/{id}/approve", id).with(as(MANAGER)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unassignShifts\": true}"))
                .andExpect(status().isOk());
        assertThat(db.queryForObject("SELECT employee_id FROM shifts WHERE id = ?", Long.class, shift)).isNull();

        // Now the leave itself blocks new shifts on those days.
        mvc.perform(post("/api/teams/{t}/shifts", team).with(as(MANAGER)).contentType(MediaType.APPLICATION_JSON)
                        .content(shiftJson(priya, "reception", "2027-02-03T09:00:00Z", "2027-02-03T17:00:00Z")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.violations[0].code").value("on_leave"));
        mvc.perform(get("/api/teams/{t}/roster", team).param("from", "2027-02-01").with(as(TOM)))
                .andExpect(jsonPath("$.leave[0].employeeName").value("Priya Nair"));
    }

    @Test
    void rejectNeedsAReasonAndOnlyTheOwnerCancels() throws Exception {
        long id = id(requestLeave(PRIYA, "2027-02-01", "2027-02-01", "UNPAID"));
        mvc.perform(post("/api/leave/{id}/reject", id).with(as(MANAGER)).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/leave/{id}/cancel", id).with(as(TOM))).andExpect(status().isForbidden());
        mvc.perform(post("/api/leave/{id}/cancel", id).with(as(PRIYA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(post("/api/leave/{id}/approve", id).with(as(OTHER_MANAGER))).andExpect(status().isForbidden());
    }
}
