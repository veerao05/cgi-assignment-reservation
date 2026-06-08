package com.cgi.reservation.exception;

/** Thrown when credit-card-payment-service returns status REJECTED for the supplied reference. */
public class CreditCardPaymentRejectedException extends RuntimeException {
    public CreditCardPaymentRejectedException(String message) {
        super(message);
    }
}
