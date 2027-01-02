package com.rosterly.domain;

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

@Entity
@Table(name = "employees")
public class Employee {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id")
    private Team team;

    private String name;
    private String email;

    /** The Entra ID account that is this person, once they have signed in. */
    @Column(name = "entra_object_id")
    private String entraObjectId;

    @Enumerated(EnumType.STRING)
    private Role role;

    @Column(name = "annual_leave_days")
    private int annualLeaveDays = 25;

    private boolean active = true;

    /** The job this person usually does: reception, nurse and so on. */
    private String position = "reception";

    /** Contracted minutes a week, to compare with what's rostered. */
    @Column(name = "contract_minutes")
    private int contractMinutes = 2250;

    @Column(name = "hourly_rate_cents")
    private int hourlyRateCents = 1400;

    protected Employee() {}

    public Employee(Team team, String name, String email, Role role) {
        this.team = team;
        this.name = name;
        this.email = email;
        this.role = role;
    }

    public Long getId() { return id; }
    public Team getTeam() { return team; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public Role getRole() { return role; }
    public int getAnnualLeaveDays() { return annualLeaveDays; }
    public boolean isActive() { return active; }
    public boolean isManager() { return role == Role.MANAGER; }
    public String getPosition() { return position; }
    public int getContractMinutes() { return contractMinutes; }
    public int getHourlyRateCents() { return hourlyRateCents; }
}
