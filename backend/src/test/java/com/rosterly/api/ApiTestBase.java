package com.rosterly.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Real PostgreSQL in a container, the real migrations, MockMvc with signed-in users. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ApiTestBase.FixedClock.class)
@TestPropertySource(properties = "rosterly.auth.dev-secret=test-secret-test-secret-test-secret-1234")
abstract class ApiTestBase {

    /** "Today" in the tests: Monday 4 January 2027, 09:00 UTC. */
    static final Instant NOW = Instant.parse("2027-01-04T09:00:00Z");

    /** One database for the whole run; started once, shared by every test class and the cached context. */
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static {
        POSTGRES.start();
    }

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate db;

    static final String MANAGER = "morgan@test.example";
    static final String PRIYA = "priya@test.example";
    static final String TOM = "tom@test.example";
    static final String OTHER_MANAGER = "olga@test.example";

    long team;
    long otherTeam;
    long priya;
    long tom;

    @BeforeEach
    void seed() {
        db.execute("TRUNCATE leave_requests, shifts, coverage_rules, closed_days, employees, teams RESTART IDENTITY CASCADE");
        team = insertTeam("Harbour Street Clinic");
        otherTeam = insertTeam("Riverside Office");
        insertEmployee(team, "Morgan Reyes", MANAGER, "MANAGER", 25);
        priya = insertEmployee(team, "Priya Nair", PRIYA, "EMPLOYEE", 25);
        tom = insertEmployee(team, "Tom Becker", TOM, "EMPLOYEE", 3);
        insertEmployee(otherTeam, "Olga Park", OTHER_MANAGER, "MANAGER", 25);
    }

    long insertTeam(String name) {
        return db.queryForObject("INSERT INTO teams (name, time_zone) VALUES (?, 'Europe/London') RETURNING id",
                Long.class, name);
    }

    long insertEmployee(long teamId, String name, String email, String role, int days) {
        return db.queryForObject("""
                INSERT INTO employees (team_id, name, email, role, annual_leave_days)
                VALUES (?, ?, ?, ?, ?) RETURNING id""", Long.class, teamId, name, email, role, days);
    }

    static RequestPostProcessor as(String email) {
        return jwt().jwt(j -> j.issuer("rosterly-dev").claim("email", email));
    }

    /** An access token as Entra ID issues it. */
    static RequestPostProcessor asEntra(String objectId, String signInName, String email) {
        return jwt().jwt(j -> j.issuer("https://login.microsoftonline.com/t/v2.0").claim("oid", objectId)
                .claim("preferred_username", signInName).claim("email", email));
    }

    static String shiftJson(Long employeeId, String position, String start, String end) {
        return """
                {"employeeId": %s, "position": "%s", "startsAt": "%s", "endsAt": "%s"}"""
                .formatted(employeeId == null ? "null" : employeeId, position, start, end);
    }
}
