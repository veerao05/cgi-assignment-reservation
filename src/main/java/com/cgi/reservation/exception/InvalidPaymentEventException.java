package com.cgi.reservation.exception;

/** Thrown when a bank-transfer payment event can't be processed (bad format, unknown reservation). */
public class InvalidPaymentEventException extends RuntimeException {
    public InvalidPaymentEventException(String message) {
        super(message);
    }
}
