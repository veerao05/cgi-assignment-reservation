package com.cgi.reservation.exception;

/** Thrown when paymentReference is required (CREDIT_CARD) but missing/blank in the request. */
public class InvalidPaymentReferenceException extends RuntimeException {
    public InvalidPaymentReferenceException(String message) {
        super(message);
    }
}
