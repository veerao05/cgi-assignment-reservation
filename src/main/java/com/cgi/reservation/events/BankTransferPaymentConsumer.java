package com.cgi.reservation.events;

import com.cgi.reservation.exception.InvalidPaymentEventException;
import com.cgi.reservation.facade.ReservationFacade;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Listens to {@code bank-transfer-payment-update}. Parses the reservationId out of the event
 * description and hands the rest of the work — dedup, audit row, accrue/confirm — to
 *
 */
@Slf4j
@Component
@Validated
@RequiredArgsConstructor
public class BankTransferPaymentConsumer {

    private final ReservationFacade reservationFacade;

    @KafkaListener(topics = "${bank-transfer.topic}")
    public void onPaymentEvent(@Valid @Payload BankTransferPaymentEvent event) {
        log.info("Received bank-transfer payment event: paymentId={}, amount={}",
                event.paymentId(), event.amountReceived());

        Long reservationId;
        try {
            reservationId = extractReservationId(event.transactionDescription());
        } catch (InvalidPaymentEventException ex) {
            // bad format -> ack and drop; redelivery wouldn't fix a malformed payload
            log.error("Dropping unprocessable event paymentId={}: {}", event.paymentId(), ex.getMessage());
            return;
        }

        reservationFacade.applyBankTransferPayment(reservationId, event);
    }

    /**
     * Pulls the reservationId out of the transaction description.
     * Spec format: {@code "<10-char E2E id> <8-char reservationId>"} e.g. "1401541457 P4145478".
     * We strip any leading non-digit characters (spec example uses "P") and parse the rest as Long,
     * which matches both the example and our actual numeric ids.
     */
    private Long extractReservationId(String description) {
        if (description == null || description.isBlank()) {
            throw new InvalidPaymentEventException("Empty transactionDescription");
        }
        String[] tokens = description.trim().split("\\s+");
        if (tokens.length < 2) {
            throw new InvalidPaymentEventException(
                    "Expected '<E2E id> <reservationId>', got: " + description);
        }
        String last = tokens[tokens.length - 1];
        String digits = last.replaceFirst("^[^0-9]+", "");
        if (digits.isEmpty()) {
            throw new InvalidPaymentEventException("No digits in reservationId token: " + last);
        }
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException ex) {
            throw new InvalidPaymentEventException("Could not parse reservationId from: " + last);
        }
    }
}
