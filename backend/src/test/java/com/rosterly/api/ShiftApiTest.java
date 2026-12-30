package com.rosterly.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class ShiftApiTest extends ApiTestBase {

    private long createShift(String who, Long employeeId, String start, String end) throws Exception {
        String body = mvc.perform(post("/api/teams/{t}/shifts", team).with(as(who))
                        .contentType(MediaType.APPLICATION_JSON).content(shiftJson(employeeId, "reception", start, end)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1"));
    }

    @Test
    void requiresSignInAndAKnownEmployee() throws Exception {
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").with(as("stranger@test.example"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/me").with(as(PRIYA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Priya Nair"))
                .andExpect(jsonPath("$.team.timeZone").value("Europe/London"));
    }

    @Test
    void onlyTheTeamsManagerPlansShifts() throws Exception {
        String body = shiftJson(priya, "reception", "2027-01-05T09:00:00Z", "2027-01-05T17:00:00Z");
        mvc.perform(post("/api/teams/{t}/shifts", team).with(as(PRIYA)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/teams/{t}/shifts", team).with(as(OTHER_MANAGER)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/teams/{t}/roster", team).param("from", "2027-01-04").with(as(OTHER_MANAGER)))
                .andExpect(status().isForbidden());
        createShift(MANAGER, priya, "2027-01-05T09:00:00Z", "2027-01-05T17:00:00Z");
        mvc.perform(get("/api/teams/{t}/roster", team).param("from", "2027-01-04").with(as(PRIYA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shifts[0].employeeName").value("Priya Nair"));
    }

    @Test
    void rulesAreEnforcedWithReasons() throws Exception {
        createShift(MANAGER, priya, "2027-01-05T09:00:00Z", "2027-01-05T17:00:00Z");
        mvc.perform(post("/api/teams/{t}/shifts", team).with(as(MANAGER)).contentType(MediaType.APPLICATION_JSON)
                        .content(shiftJson(priya, "reception", "2027-01-05T16:00:00Z", "2027-01-05T20:00:00Z")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Priya Nair can't take this shift"))
                .andExpect(jsonPath("$.violations[0].code").value("overlap"));
        mvc.perform(post("/api/teams/{t}/shifts", team).with(as(MANAGER)).contentType(MediaType.APPLICATION_JSON)
                        .content(shiftJson(priya, "reception", "2027-01-06T01:00:00Z", "2027-01-06T05:00:00Z")))
                .andExpect(jsonPath("$.violations[0].code").value("rest_too_short"));
        // Nothing was saved by the rejected attempts.
        assertThat(db.queryForObject("SELECT count(*) FROM shifts", Integer.class)).isEqualTo(1);
    }

    @Test
    void checkPreviewsWithoutSaving() throws Exception {
        createShift(MANAGER, priya, "2027-01-05T09:00:00Z", "2027-01-05T17:00:00Z");
        mvc.perform(post("/api/teams/{t}/shifts/check", team).with(as(MANAGER)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId": %d, "startsAt": "2027-01-05T12:00:00Z", "endsAt": "2027-01-05T14:00:00Z"}"""
                                .formatted(priya)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("overlap"));
        assertThat(db.queryForObject("SELECT count(*) FROM shifts", Integer.class)).isEqualTo(1);
    }

    @Test
    void updatesNeedTheCurrentVersion() throws Exception {
        long id = createShift(MANAGER, priya, "2027-01-05T09:00:00Z", "2027-01-05T17:00:00Z");
        String moved = shiftJson(priya, "reception", "2027-01-05T10:00:00Z", "2027-01-05T18:00:00Z");
        mvc.perform(put("/api/shifts/{id}", id).with(as(MANAGER)).contentType(MediaType.APPLICATION_JSON).content(moved))
                .andExpect(status().isPreconditionRequired());
        mvc.perform(put("/api/shifts/{id}", id).with(as(MANAGER)).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(moved))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""));
        // A second manager still holding version 0 can't overwrite that change.
        mvc.perform(put("/api/shifts/{id}", id).with(as(MANAGER)).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(moved))
                .andExpect(status().isConflict());
    }

    @Test
    void movingAShiftIgnoresItsOwnOldTimes() throws Exception {
        long id = createShift(MANAGER, priya, "2027-01-05T09:00:00Z", "2027-01-05T17:00:00Z");
        mvc.perform(put("/api/shifts/{id}", id).with(as(MANAGER)).header("If-Match", "0")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shiftJson(priya, "reception", "2027-01-05T08:00:00Z", "2027-01-05T16:00:00Z")))
                .andExpect(status().isOk());
    }

    @Test
    void concurrentBookingsOfOnePersonCannotOverlap() throws Exception {
        // Two managers press save at the same moment for overlapping shifts. The row lock on the
        // employee serialises them, so exactly one wins.
        var ready = new CountDownLatch(1);
        List<Callable<Integer>> attempts = new ArrayList<>();
        for (String start : List.of("2027-01-07T09:00:00Z", "2027-01-07T12:00:00Z")) {
            attempts.add(() -> {
                ready.await();
                String end = start.replace("T09", "T17").replace("T12", "T20");
                return mvc.perform(post("/api/teams/{t}/shifts", team).with(as(MANAGER))
                                .contentType(MediaType.APPLICATION_JSON).content(shiftJson(priya, "reception", start, end)))
                        .andReturn().getResponse().getStatus();
            });
        }
        try (var pool = Executors.newFixedThreadPool(2)) {
            var futures = attempts.stream().map(pool::submit).toList();
            ready.countDown();
            List<Integer> codes = new ArrayList<>();
            for (var f : futures) {
                codes.add(f.get());
            }
            assertThat(codes).containsExactlyInAnyOrder(201, 422);
        }
        assertThat(db.queryForObject("SELECT count(*) FROM shifts", Integer.class)).isEqualTo(1);
    }

    @Test
    void coverageShowsGapsByPosition() throws Exception {
        db.update("INSERT INTO coverage_rules (team_id, day_of_week, position, headcount) VALUES (?, 2, 'reception', 2)", team);
        createShift(MANAGER, priya, "2027-01-05T09:00:00Z", "2027-01-05T17:00:00Z");
        createShift(MANAGER, null, "2027-01-05T09:00:00Z", "2027-01-05T17:00:00Z");
        mvc.perform(get("/api/teams/{t}/coverage", team).param("week", "2027-01-06").with(as(PRIYA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7))
                .andExpect(jsonPath("$[1].date").value("2027-01-05"))
                .andExpect(jsonPath("$[1].covered").value(false))
                .andExpect(jsonPath("$[1].positions[0].required").value(2))
                .andExpect(jsonPath("$[1].positions[0].assigned").value(1))
                .andExpect(jsonPath("$[1].positions[0].open").value(1))
                .andExpect(jsonPath("$[1].positions[0].gap").value(1))
                .andExpect(jsonPath("$[0].covered").value(true));
    }

    @Test
    void aClosedDayNeedsNobody() throws Exception {
        db.update("INSERT INTO coverage_rules (team_id, day_of_week, position, headcount) VALUES (?, 5, 'reception', 2)", team);
        db.update("INSERT INTO closed_days (team_id, closed_on) VALUES (?, DATE '2027-01-01')", team);
        mvc.perform(get("/api/teams/{t}/coverage", team).param("week", "2027-01-01").with(as(PRIYA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[4].date").value("2027-01-01"))
                .andExpect(jsonPath("$[4].covered").value(true))
                .andExpect(jsonPath("$[4].positions").isEmpty());
        mvc.perform(get("/api/teams/{t}/coverage", team).param("week", "2027-01-08").with(as(PRIYA)))
                .andExpect(jsonPath("$[4].covered").value(false));
    }

    @Test
    void invalidBodiesGetFieldErrors() throws Exception {
        mvc.perform(post("/api/teams/{t}/shifts", team).with(as(MANAGER)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"position\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.position").exists())
                .andExpect(jsonPath("$.fields.startsAt").exists());
    }
}
