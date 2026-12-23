package com.rosterly.domain;

import com.rosterly.rules.RosterPolicy;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.ZoneId;

@Entity
@Table(name = "teams")
public class Team {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Column(name = "time_zone")
    private String timeZone;

    @Column(name = "min_rest_minutes")
    private int minRestMinutes = 660;

    @Column(name = "max_weekly_minutes")
    private int maxWeeklyMinutes = 2880;

    @Column(name = "max_shift_minutes")
    private int maxShiftMinutes = 720;

    private String currency = "GBP";

    protected Team() {}

    public Team(String name, ZoneId zone) {
        this.name = name;
        this.timeZone = zone.getId();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getCurrency() { return currency; }
    public ZoneId zone() { return ZoneId.of(timeZone); }

    public RosterPolicy policy() {
        return new RosterPolicy(zone(), Duration.ofMinutes(minRestMinutes), Duration.ofMinutes(maxWeeklyMinutes),
                Duration.ofMinutes(maxShiftMinutes));
    }
}
