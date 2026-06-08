package com.cgi.reservation.service;

import com.cgi.reservation.events.BankTransferPaymentEvent;
import com.cgi.reservation.models.Payment;
import com.cgi.reservation.models.enums.PaymentMode;
import com.cgi.reservation.repository.PaymentRepository;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Owns the payment audit table. Encapsulates Payment construction so callers only
 * supply business inputs (reservationId, amount, references) — no entity assembly.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;

    public boolean isBankTransferProcessed(String paymentId) {
        return paymentId != null
                && paymentRepository.existsByPaymentReferenceAndPaymentMode(
                        paymentId, PaymentMode.BANK_TRANSFER);
    }

    /**
     * Records the single up-front audit row for a CASH or CREDIT_CARD booking.
     * {@code paymentReference} is null for CASH, the upstream ref for CREDIT_CARD.
     */
    public void recordUpFrontPayment(Long reservationId, PaymentMode mode,
                                     BigDecimal amount, String paymentReference) {
        Payment saved = paymentRepository.save(Payment.builder()
                .reservationId(reservationId)
                .paymentMode(mode)
                .amount(amount)
                .paymentReference(paymentReference)
                .build());
        log.debug("Recorded {} payment id={} for reservationId={} (amount={})",
                mode, saved.getId(), reservationId, amount);
    }

    public void recordBankTransferPayment(Long reservationId, BankTransferPaymentEvent event) {
        Payment saved = paymentRepository.save(Payment.builder()
                .reservationId(reservationId)
                .paymentMode(PaymentMode.BANK_TRANSFER)
                .amount(event.amountReceived())
                .paymentReference(event.paymentId())
                .debtorAccountNumber(event.debtorAccountNumber())
                .transactionDescription(event.transactionDescription())
                .build());
        log.debug("Recorded bank-transfer payment id={} for reservationId={} (paymentId={}, amount={})",
                saved.getId(), reservationId, event.paymentId(), event.amountReceived());
    }
}
