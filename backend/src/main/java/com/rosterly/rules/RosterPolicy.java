package com.rosterly.rules;

import java.time.Duration;
import java.time.ZoneId;

/** Working-time limits for one team. Defaults follow the EU Working Time Directive. */
public record RosterPolicy(ZoneId zone, Duration minRest, Duration maxWeekly, Duration maxShift) {

    public RosterPolicy {
        if (minRest.isNegative() || maxWeekly.isNegative() || maxShift.isZero() || maxShift.isNegative()) {
            throw new IllegalArgumentException("policy durations must be positive");
        }
    }

    public static RosterPolicy standard(ZoneId zone) {
        return new RosterPolicy(zone, Duration.ofHours(11), Duration.ofHours(48), Duration.ofHours(12));
    }
}
