package com.rosterly.rules;

/** One broken rule, with a stable code for clients and a sentence for people. */
public record Violation(String code, String message) {

    public static final String INVALID_TIMES = "invalid_times";
    public static final String SHIFT_TOO_LONG = "shift_too_long";
    public static final String OVERLAP = "overlap";
    public static final String REST_TOO_SHORT = "rest_too_short";
    public static final String WEEKLY_HOURS = "weekly_hours";
    public static final String ON_LEAVE = "on_leave";
}
