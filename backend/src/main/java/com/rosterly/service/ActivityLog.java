package com.rosterly.service;

import com.rosterly.domain.Employee;
import com.rosterly.domain.Shift;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Writes one line per change to the roster, in plain words, for the team's activity feed.
 * Runs inside the caller's transaction, so a change and its line are saved together.
 */
@Service
public class ActivityLog {

    public record Entry(long id, Long actorId, String actorName, String type, String summary, Instant occurredAt) {}

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final JdbcTemplate db;
    private final Clock clock;

    public ActivityLog(JdbcTemplate db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    public void record(long teamId, Employee actor, String type, String summary) {
        db.update("INSERT INTO roster_events (team_id, actor_id, type, summary, occurred_at) VALUES (?, ?, ?, ?, ?)",
                teamId, actor == null ? null : actor.getId(), type, summary, Timestamp.from(clock.instant()));
    }

    public List<Entry> recent(long teamId, int limit) {
        return db.query("""
                SELECT r.id, r.actor_id, e.name, r.type, r.summary, r.occurred_at
                FROM roster_events r LEFT JOIN employees e ON e.id = r.actor_id
                WHERE r.team_id = ? ORDER BY r.occurred_at DESC, r.id DESC LIMIT ?""",
                (rs, i) -> new Entry(rs.getLong(1), (Long) rs.getObject(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getTimestamp(6).toInstant()),
                teamId, Math.min(Math.max(limit, 1), 200));
    }

    /** "a nurse shift on Tue 22 Dec, 08:00–16:00" in the team's time zone. */
    public static String describe(Shift s, ZoneId zone) {
        return describe(s.getPosition(), s.getStartsAt(), s.getEndsAt(), zone);
    }

    public static String describe(String position, Instant start, Instant end, ZoneId zone) {
        var a = start.atZone(zone);
        var b = end.atZone(zone);
        return "%s %s shift on %s, %s–%s".formatted(article(position), position, DAY.format(a), TIME.format(a), TIME.format(b));
    }

    private static String article(String word) {
        return word.isEmpty() || "aeiou".indexOf(Character.toLowerCase(word.charAt(0))) < 0 ? "a" : "an";
    }
}
