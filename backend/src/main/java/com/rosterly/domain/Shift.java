package com.rosterly.domain;

import com.rosterly.rules.RosterRules.Interval;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

@Entity
@Table(name = "shifts")
public class Shift {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id")
    private Team team;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
    private Employee employee;

    private String position;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    private String note;

    @Version
    private int version;

    protected Shift() {}

    public Shift(Team team, String position, Instant startsAt, Instant endsAt, String note) {
        this.team = team;
        this.position = position;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.note = note;
    }

    public Interval interval() { return new Interval(startsAt, endsAt); }

    public void reschedule(String position, Instant startsAt, Instant endsAt, String note) {
        this.position = position;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.note = note;
    }

    public void assign(Employee employee) { this.employee = employee; }

    public Long getId() { return id; }
    public Team getTeam() { return team; }
    public Employee getEmployee() { return employee; }
    public String getPosition() { return position; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public String getNote() { return note; }
    public int getVersion() { return version; }
}
