package com.cgi.reservation.util;

import com.cgi.reservation.exception.InvalidReservationException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Cross-field rules on reservation dates that can't be expressed with single-field
 * bean-validation annotations on the DTO.
 */
public final class ReservationValidator {

    /** Assignment rule: a room cannot be reserved for more than 30 days. */
    public static final long MAX_RESERVATION_DAYS = 30;

    private ReservationValidator() {
        // utility class — not instantiable
    }

    /**
     * Enforces:
     *  - {@code endDate} must be after {@code startDate} (positive nights)
     *  - duration must not exceed {@value #MAX_RESERVATION_DAYS} days
     */
    public static void validateDuration(LocalDate startDate, LocalDate endDate) {
        long nights = ChronoUnit.DAYS.between(startDate, endDate);
        if (nights <= 0) {
            throw new InvalidReservationException(
                    "endDate must be after startDate");
        }
        if (nights > MAX_RESERVATION_DAYS) {
            throw new InvalidReservationException(
                    "A room cannot be reserved for more than " + MAX_RESERVATION_DAYS + " days");
        }
    }
}
