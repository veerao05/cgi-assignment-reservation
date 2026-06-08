package com.cgi.reservation.dto;

import com.cgi.reservation.models.enums.ReservationStatus;

/**
 * Outbound representation of a reservation.
 */
public record ReservationResponse(
        String reservationId,
        ReservationStatus status
) {
}
