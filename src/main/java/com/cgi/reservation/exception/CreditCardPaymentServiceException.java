package com.cgi.reservation.exception;

/** Thrown when credit-card-payment-service is unreachable, times out, or returns an unusable response. */
public class CreditCardPaymentServiceException extends RuntimeException {
    public CreditCardPaymentServiceException(String message) {
        super(message);
    }
    public CreditCardPaymentServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
