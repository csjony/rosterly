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

    @Enumerated(EnumType.STRING)
    private Role role;

    @Column(name = "annual_leave_days")
    private int annualLeaveDays = 25;

    private boolean active = true;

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
}
