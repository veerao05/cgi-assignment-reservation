package com.cgi.reservation.service;

import com.cgi.reservation.client.creditcard.CreditCardPaymentClient;
import com.cgi.reservation.client.creditcard.dto.CreditCardPaymentStatus;
import com.cgi.reservation.dto.ReservationRequest;
import com.cgi.reservation.exception.CreditCardPaymentRejectedException;
import com.cgi.reservation.exception.InvalidPaymentReferenceException;
import com.cgi.reservation.models.enums.ReservationStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Decides the initial status of a new reservation from the payment mode.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReservationStatusResolver {

    private final CreditCardPaymentClient creditCardPaymentClient;

    /**
     * Cash and bank-transfer are decided locally; credit-card requires a synchronous
     * round-trip to credit-card-payment-service and may throw.
     */
    public ReservationStatus resolveStatus(ReservationRequest request) {
        return switch (request.paymentMode()) {
            case CASH -> ReservationStatus.CONFIRMED;
            case BANK_TRANSFER -> ReservationStatus.PENDING_PAYMENT;   // confirmed later by Kafka consumer
            case CREDIT_CARD -> resolveCreditCardStatus(request.paymentReference());
        };
    }

    /**
     * Hits credit-card-payment-service and returns CONFIRMED — or throws if the reference is
     */
    private ReservationStatus resolveCreditCardStatus(String paymentReference) {
        if (paymentReference == null || paymentReference.isBlank()) {
            throw new InvalidPaymentReferenceException(
                    "paymentReference is required when paymentMode is CREDIT_CARD");
        }

        CreditCardPaymentStatus upstream = creditCardPaymentClient.getPaymentStatus(paymentReference);

        if (upstream == CreditCardPaymentStatus.CONFIRMED) {
            log.info("Credit-card payment CONFIRMED for paymentReference={}", paymentReference);
            return ReservationStatus.CONFIRMED;
        }
        log.warn("Credit-card payment REJECTED for paymentReference={}", paymentReference);
        throw new CreditCardPaymentRejectedException(
                "Credit-card payment rejected for paymentReference=" + paymentReference);
    }
}
