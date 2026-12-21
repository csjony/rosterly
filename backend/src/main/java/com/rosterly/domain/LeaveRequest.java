package com.rosterly.domain;

import com.rosterly.rules.RosterRules.LeaveDays;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "leave_requests")
public class LeaveRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id")
    private Employee employee;

    @Column(name = "first_day")
    private LocalDate firstDay;

    @Column(name = "last_day")
    private LocalDate lastDay;

    @Enumerated(EnumType.STRING)
    private LeaveType type;

    @Enumerated(EnumType.STRING)
    private LeaveStatus status = LeaveStatus.PENDING;

    private String reason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by")
    private Employee decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision_note")
    private String decisionNote;

    @Version
    private int version;

    protected LeaveRequest() {}

    public LeaveRequest(Employee employee, LocalDate firstDay, LocalDate lastDay, LeaveType type, String reason) {
        this.employee = employee;
        this.firstDay = firstDay;
        this.lastDay = lastDay;
        this.type = type;
        this.reason = reason;
    }

    public LeaveDays days() { return new LeaveDays(firstDay, lastDay); }

    public void decide(LeaveStatus outcome, Employee manager, String note, Instant at) {
        this.status = outcome;
        this.decidedBy = manager;
        this.decisionNote = note;
        this.decidedAt = at;
    }

    public void cancel() { this.status = LeaveStatus.CANCELLED; }

    public Long getId() { return id; }
    public Employee getEmployee() { return employee; }
    public LocalDate getFirstDay() { return firstDay; }
    public LocalDate getLastDay() { return lastDay; }
    public LeaveType getType() { return type; }
    public LeaveStatus getStatus() { return status; }
    public String getReason() { return reason; }
    public Employee getDecidedBy() { return decidedBy; }
    public Instant getDecidedAt() { return decidedAt; }
    public String getDecisionNote() { return decisionNote; }
    public int getVersion() { return version; }
}
