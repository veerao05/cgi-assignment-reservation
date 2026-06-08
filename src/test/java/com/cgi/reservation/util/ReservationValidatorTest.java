package com.cgi.reservation.util;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cgi.reservation.exception.InvalidReservationException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ReservationValidatorTest {

    private static final LocalDate START = LocalDate.of(2026, 6, 1);

    @Test
    void acceptsOneNight() {
        assertThatCode(() -> ReservationValidator.validateDuration(START, START.plusDays(1)))
                .doesNotThrowAnyException();
    }

    @Test
    void acceptsExactlyMaxNights() {
        assertThatCode(() -> ReservationValidator.validateDuration(START, START.plusDays(30)))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsSameDayCheckInAndCheckOut() {
        assertThatThrownBy(() -> ReservationValidator.validateDuration(START, START))
                .isInstanceOf(InvalidReservationException.class)
                .hasMessageContaining("endDate must be after startDate");
    }

    @Test
    void rejectsEndBeforeStart() {
        assertThatThrownBy(() -> ReservationValidator.validateDuration(START, START.minusDays(1)))
                .isInstanceOf(InvalidReservationException.class)
                .hasMessageContaining("endDate must be after startDate");
    }

    @Test
    void rejectsDurationOverMax() {
        assertThatThrownBy(() -> ReservationValidator.validateDuration(START, START.plusDays(31)))
                .isInstanceOf(InvalidReservationException.class)
                .hasMessageContaining("30 days");
    }
}
