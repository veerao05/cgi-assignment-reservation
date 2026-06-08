package com.cgi.reservation.exception;

/** Thrown when a reservation request violates a business rule (e.g. duration too long). */
public class InvalidReservationException extends RuntimeException {
    public InvalidReservationException(String message) {
        super(message);
    }
}
