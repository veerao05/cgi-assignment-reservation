package com.cgi.reservation.client.creditcard.dto;

import lombok.Builder;

/**
 * Request body for credit-card-payment-service POST /payment-status.
 */
@Builder
public record CCPaymentStatusRetrievalRequest(String paymentReference) {
}
