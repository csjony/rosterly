package com.rosterly.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** Open-shift claims, copying a week, hours and cost, the dashboards and the activity feed. */
class PlanningApiTest extends ApiTestBase {

    private long shift(Long employeeId, String position, String start, String end) throws Exception {
        String body = mvc.perform(post("/api/teams/{t}/shifts", team).with(as(MANAGER))
                        .contentType(MediaType.APPLICATION_JSON).content(shiftJson(employeeId, position, start, end)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1"));
    }

    @Test
    void anEmployeeTakesAnOpenShiftForTheirPositionOnce() throws Exception {
        long open = shift(null, "reception", "2027-01-05T09:00:00Z", "2027-01-05T17:00:00Z");
        long nurse = shift(null, "nurse", "2027-01-06T09:00:00Z", "2027-01-06T17:00:00Z");

        mvc.perform(post("/api/shifts/{id}/claim", nurse).with(as(PRIYA)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.violations[0].code").value("wrong_position"));
        mvc.perform(post("/api/shifts/{id}/claim", open).with(as(PRIYA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeName").value("Priya Nair"));
        mvc.perform(post("/api/shifts/{id}/claim", open).with(as(TOM)))
                .andExpect(status().isConflict());

        mvc.perform(get("/api/teams/{t}/activity", team).with(as(TOM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].summary").value("Priya Nair took the open reception shift on Tue 5 Jan, 09:00–17:00"))
                .andExpect(jsonPath("$[0].actorName").value("Priya Nair"));
    }

    @Test
    void aClaimStillHasToPassTheRules() throws Exception {
        shift(priya, "reception", "2027-01-05T09:00:00Z", "2027-01-05T17:00:00Z");
        long late = shift(null, "reception", "2027-01-05T20:00:00Z", "2027-01-05T23:00:00Z");

        mvc.perform(post("/api/shifts/{id}/claim", late).with(as(PRIYA)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.violations[0].code").value("rest_too_short"));
    }

    @Test
    void copyingAWeekKeepsPeopleWhereTheRulesAllowAndOpensTheRest() throws Exception {
        shift(priya, "reception", "2027-01-05T09:00:00Z", "2027-01-05T17:00:00Z");
        shift(tom, "reception", "2027-01-05T09:00:00Z", "2027-01-05T17:00:00Z");
        shift(null, "reception", "2027-01-06T09:00:00Z", "2027-01-06T13:00:00Z");

        // Tom is off on Tuesday of the following week.
        String leave = mvc.perform(post("/api/leave").with(as(TOM)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstDay\":\"2027-01-12\",\"lastDay\":\"2027-01-12\",\"type\":\"ANNUAL\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long leaveId = Long.parseLong(leave.replaceAll(".*\"id\":(\\d+).*", "$1"));
        mvc.perform(post("/api/leave/{id}/approve", leaveId).with(as(MANAGER))).andExpect(status().isOk());

        String copy = "{\"from\":\"2027-01-04\",\"to\":\"2027-01-11\"}";
        mvc.perform(post("/api/teams/{t}/roster/copy", team).with(as(PRIYA)).contentType(MediaType.APPLICATION_JSON).content(copy))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/teams/{t}/roster/copy", team).with(as(MANAGER)).contentType(MediaType.APPLICATION_JSON).content(copy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(3))
                .andExpect(jsonPath("$.assigned").value(1))
                .andExpect(jsonPath("$.leftOpen[0].employeeName").value("Tom Becker"))
                .andExpect(jsonPath("$.leftOpen[0].violations[0].code").value("on_leave"));
        mvc.perform(post("/api/teams/{t}/roster/copy", team).with(as(MANAGER)).contentType(MediaType.APPLICATION_JSON).content(copy))
                .andExpect(status().isConflict());

        int open = db.queryForObject("SELECT count(*) FROM shifts WHERE employee_id IS NULL AND starts_at >= '2027-01-11'", Integer.class);
        assertThat(open).isEqualTo(2);
    }

    @Test
    void hoursAndCostAreForTheManager() throws Exception {
        shift(priya, "reception", "2027-01-05T09:00:00Z", "2027-01-05T17:00:00Z");
        shift(null, "reception", "2027-01-06T09:00:00Z", "2027-01-06T13:00:00Z");

        mvc.perform(get("/api/teams/{t}/hours", team).param("week", "2027-01-07").with(as(PRIYA)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/teams/{t}/hours", team).param("week", "2027-01-07").with(as(MANAGER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.week").value("2027-01-04"))
                .andExpect(jsonPath("$.scheduledMinutes").value(480))
                .andExpect(jsonPath("$.openShifts").value(1))
                .andExpect(jsonPath("$.openMinutes").value(240))
                .andExpect(jsonPath("$.costCents").value(11200)) // 8 h at the default 14.00
                .andExpect(jsonPath("$.people[0].name").value("Priya Nair"))
                .andExpect(jsonPath("$.people[0].contractMinutes").value(2250));
    }

    @Test
    void theManagerSeesTheDayAndEmployeesSeeTheirOwn() throws Exception {
        shift(priya, "reception", "2027-01-04T08:00:00Z", "2027-01-04T16:00:00Z"); // on now (09:00)
        shift(null, "reception", "2027-01-07T09:00:00Z", "2027-01-07T17:00:00Z");
        mvc.perform(post("/api/leave").with(as(PRIYA)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstDay\":\"2027-01-04\",\"lastDay\":\"2027-01-04\",\"type\":\"SICK\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/teams/{t}/dashboard", team).with(as(PRIYA))).andExpect(status().isForbidden());
        mvc.perform(get("/api/teams/{t}/dashboard", team).with(as(MANAGER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2027-01-04"))
                .andExpect(jsonPath("$.onNow[0].employeeName").value("Priya Nair"))
                .andExpect(jsonPath("$.openShifts.length()").value(1))
                .andExpect(jsonPath("$.pendingLeave").value(1))
                .andExpect(jsonPath("$.activity[0].type").value("leave_requested"));

        mvc.perform(get("/api/teams/{t}/leave/pending", team).with(as(MANAGER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].leave.employeeName").value("Priya Nair"))
                .andExpect(jsonPath("$[0].clashingShifts.length()").value(1));

        mvc.perform(get("/api/me/overview").with(as(TOM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openForMe.length()").value(1))
                .andExpect(jsonPath("$.contractMinutes").value(2250))
                .andExpect(jsonPath("$.teamToday[0].employeeName").value("Priya Nair"));
    }
}
