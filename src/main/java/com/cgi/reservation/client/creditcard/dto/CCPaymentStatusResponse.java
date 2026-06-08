package com.cgi.reservation.client.creditcard.dto;

import java.time.Instant;

/**
 * Response body for credit-card-payment-service POST /payment-status.
 */
public record CCPaymentStatusResponse(
        Instant lastUpdateDate,
        CreditCardPaymentStatus status
) {
}
