package com.rosterly.domain;

public enum LeaveType {
    ANNUAL, SICK, UNPAID;

    /** Only annual leave comes out of the yearly allowance. */
    public boolean countsAgainstAllowance() {
        return this == ANNUAL;
    }
}
