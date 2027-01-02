package com.rosterly.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Who is who, what colleagues may know, and what happens when two things arrive at once. */
class PrivacyAndRacesTest extends ApiTestBase {

    private MockHttpServletRequestBuilder askForLeave(String who, String first, String last, String type) {
        return post("/api/leave").with(as(who)).contentType(MediaType.APPLICATION_JSON).content("""
                {"firstDay": "%s", "lastDay": "%s", "type": "%s", "reason": "surgery"}""".formatted(first, last, type));
    }

    private MockHttpServletRequestBuilder approve(long leave) {
        return post("/api/leave/{id}/approve", leave).with(as(MANAGER)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"unassignShifts\": true}");
    }

    private long lastLeave() {
        return db.queryForObject("SELECT max(id) FROM leave_requests", Long.class);
    }

    private List<Integer> together(List<MockHttpServletRequestBuilder> requests) throws Exception {
        var ready = new CountDownLatch(1);
        List<Callable<Integer>> calls = new ArrayList<>();
        for (var r : requests) {
            calls.add(() -> {
                ready.await();
                return mvc.perform(r).andReturn().getResponse().getStatus();
            });
        }
        try (var pool = Executors.newFixedThreadPool(calls.size())) {
            var futures = calls.stream().map(pool::submit).toList();
            ready.countDown();
            List<Integer> codes = new ArrayList<>();
            for (var f : futures) {
                codes.add(f.get());
            }
            return codes;
        }
    }

    @Test
    void colleaguesSeeWhoIsAwayButNotWhy() throws Exception {
        mvc.perform(askForLeave(PRIYA, "2027-01-05", "2027-01-06", "SICK")).andExpect(status().isCreated());
        mvc.perform(approve(lastLeave())).andExpect(status().isOk());
        var roster = get("/api/teams/{t}/roster", team).param("from", "2027-01-04");
        mvc.perform(roster.with(as(TOM)))
                .andExpect(jsonPath("$.leave[0].employeeName").value("Priya Nair"))
                .andExpect(jsonPath("$.leave[0].type").doesNotExist())
                .andExpect(jsonPath("$.leave[0].reason").doesNotExist());
        mvc.perform(get("/api/teams/{t}/roster", team).param("from", "2027-01-04").with(as(MANAGER)))
                .andExpect(jsonPath("$.leave[0].type").value("SICK"));
        mvc.perform(get("/api/teams/{t}/roster", team).param("from", "2027-01-04").with(as(PRIYA)))
                .andExpect(jsonPath("$.leave[0].reason").value("surgery"));
        String feed = mvc.perform(get("/api/teams/{t}/activity", team).with(as(TOM)))
                .andReturn().getResponse().getContentAsString();
        assertThat(feed).contains("Priya Nair").doesNotContainIgnoringCase("sick").doesNotContain("surgery");
    }

    @Test
    void anEntraAccountIsTiedToOnePersonFromTheFirstSignIn() throws Exception {
        mvc.perform(get("/api/me").with(asEntra("oid-priya", PRIYA, null))).andExpect(jsonPath("$.name").value("Priya Nair"));
        // Her account is renamed: still her.
        mvc.perform(get("/api/me").with(asEntra("oid-priya", "priya.new@test.example", null)))
                .andExpect(jsonPath("$.name").value("Priya Nair"));
        // Someone else gets her old address: not her.
        mvc.perform(get("/api/me").with(asEntra("oid-other", PRIYA, null))).andExpect(status().isForbidden());
        // Anyone can write a manager's address in their account's e-mail field: it isn't looked at.
        mvc.perform(get("/api/me").with(asEntra("oid-mallory", "mallory@test.example", MANAGER)))
                .andExpect(status().isForbidden());
    }

    @RepeatedTest(5)
    void twoRequestsAtOnceCannotSpendTheSameAllowance() throws Exception {
        // Tom has 3 days a year and asks for 2 and 2.
        var codes = together(List.of(askForLeave(TOM, "2027-02-01", "2027-02-02", "ANNUAL"),
                askForLeave(TOM, "2027-02-08", "2027-02-09", "ANNUAL")));
        assertThat(codes).containsExactlyInAnyOrder(201, 422);
    }

    @RepeatedTest(5)
    void aShiftAndLeaveForTheSameDayCannotPassEachOther() throws Exception {
        mvc.perform(askForLeave(PRIYA, "2027-01-07", "2027-01-07", "ANNUAL")).andExpect(status().isCreated());
        together(List.of(approve(lastLeave()),
                post("/api/teams/{t}/shifts", team).with(as(MANAGER)).contentType(MediaType.APPLICATION_JSON)
                        .content(shiftJson(priya, "reception", "2027-01-07T09:00:00Z", "2027-01-07T17:00:00Z"))));
        // Whichever came first, nobody who is away holds a shift.
        assertThat(db.queryForObject("SELECT count(*) FROM shifts WHERE employee_id IS NOT NULL", Integer.class)).isZero();
    }

    @RepeatedTest(3)
    void twoManagersCopyingAWeekCopyItOnce() throws Exception {
        db.update("""
                INSERT INTO shifts (team_id, position, starts_at, ends_at)
                VALUES (?, 'reception', '2027-01-05 09:00Z', '2027-01-05 17:00Z')""", team);
        var copy = List.of(1, 2, 3).stream().map(i ->
                post("/api/teams/{t}/roster/copy", team).with(as(MANAGER)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"from\": \"2027-01-04\", \"to\": \"2027-01-11\"}")).toList();
        assertThat(together(copy)).containsExactlyInAnyOrder(200, 409, 409);
        assertThat(db.queryForObject("SELECT count(*) FROM shifts", Integer.class)).isEqualTo(2);
    }

    @Test
    void deletingNeedsTheVersionThatWasSeen() throws Exception {
        long shift = db.queryForObject("""
                INSERT INTO shifts (team_id, position, starts_at, ends_at)
                VALUES (?, 'reception', '2027-01-05 09:00Z', '2027-01-05 17:00Z') RETURNING id""", Long.class, team);
        mvc.perform(delete("/api/shifts/{id}", shift).with(as(MANAGER))).andExpect(status().isPreconditionRequired());
        // Priya takes the open shift while the manager still has the old page open.
        mvc.perform(post("/api/shifts/{id}/claim", shift).with(as(PRIYA))).andExpect(status().isOk());
        mvc.perform(delete("/api/shifts/{id}", shift).header("If-Match", "\"0\"").with(as(MANAGER)))
                .andExpect(status().isConflict());
        mvc.perform(delete("/api/shifts/{id}", shift).header("If-Match", "\"1\"").with(as(MANAGER)))
                .andExpect(status().isNoContent());
    }

    @Test
    void bankHolidaysDoNotUseUpLeave() throws Exception {
        db.update("INSERT INTO closed_days VALUES (?, '2027-03-26'), (?, '2027-03-29')", team, team);
        // Thursday before Easter to Tuesday after: 2 of Tom's 3 days.
        mvc.perform(askForLeave(TOM, "2027-03-25", "2027-03-30", "ANNUAL")).andExpect(status().isCreated());
        mvc.perform(get("/api/leave/balance").param("year", "2027").with(as(TOM))).andExpect(jsonPath("$.pending").value(2));
        mvc.perform(get("/api/leave/balance").param("year", "999999999").with(as(TOM))).andExpect(status().isBadRequest());
    }
}
