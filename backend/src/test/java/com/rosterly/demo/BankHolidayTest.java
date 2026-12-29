package com.rosterly.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class BankHolidayTest {

    private static boolean closed(String day) {
        return DemoData.bankHoliday(LocalDate.parse(day));
    }

    @Test
    void knowsEnglandsBankHolidaysAndTheirSubstitutes() {
        // 2026: Christmas on a Friday, Boxing Day on a Saturday moves to Monday 28 Dec.
        assertThat(closed("2026-12-25")).isTrue();
        assertThat(closed("2026-12-28")).isTrue();
        assertThat(closed("2027-01-01")).isTrue();
        // Easter 2027 is 28 March: Good Friday and Easter Monday.
        assertThat(closed("2027-03-26")).isTrue();
        assertThat(closed("2027-03-29")).isTrue();
        assertThat(closed("2027-05-03")).isTrue();
        assertThat(closed("2027-05-31")).isTrue();
        assertThat(closed("2027-08-30")).isTrue();
        // 2022: New Year on a Saturday moves to Monday 3 Jan.
        assertThat(closed("2022-01-03")).isTrue();
    }

    @Test
    void ordinaryDaysAreOpen() {
        assertThat(closed("2026-12-29")).isFalse();
        assertThat(closed("2027-01-04")).isFalse();
        assertThat(closed("2027-03-25")).isFalse();
    }
}
