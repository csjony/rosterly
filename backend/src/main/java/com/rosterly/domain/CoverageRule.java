package com.rosterly.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** How many people a position needs on a given weekday (1 = Monday). */
@Entity
@Table(name = "coverage_rules")
public class CoverageRule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "team_id")
    private Long teamId;

    @Column(name = "day_of_week")
    private short dayOfWeek;

    private String position;
    private int headcount;

    protected CoverageRule() {}

    public CoverageRule(Long teamId, int dayOfWeek, String position, int headcount) {
        this.teamId = teamId;
        this.dayOfWeek = (short) dayOfWeek;
        this.position = position;
        this.headcount = headcount;
    }

    public int getDayOfWeek() { return dayOfWeek; }
    public String getPosition() { return position; }
    public int getHeadcount() { return headcount; }
}
