package com.cgi.reservation.events;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/**
 * Payload of one message on the {@code bank-transfer-payment-update} topic..
 */
public record BankTransferPaymentEvent(
        @NotBlank(message = "paymentId is required")
        String paymentId,

        @JsonProperty("debtorAccountnumber")
        String debtorAccountNumber,

        @NotNull(message = "amountReceived is required")
        @Positive(message = "amountReceived must be positive")
        BigDecimal amountReceived,

        @NotBlank(message = "transactionDescription is required")
        String transactionDescription
) {
}
