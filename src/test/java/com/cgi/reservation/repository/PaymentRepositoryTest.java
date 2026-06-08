package com.cgi.reservation.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.cgi.reservation.models.Payment;
import com.cgi.reservation.models.enums.PaymentMode;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

@DataJpaTest
class PaymentRepositoryTest {

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private TestEntityManager em;

    @Test
    void exists_returnsFalse_whenTableEmpty() {
        assertThat(paymentRepository.existsByPaymentReferenceAndPaymentMode(
                "PAY-1", PaymentMode.BANK_TRANSFER)).isFalse();
    }

    @Test
    void exists_returnsTrue_whenReferenceAndModeBothMatch() {
        em.persistAndFlush(payment("PAY-1", PaymentMode.BANK_TRANSFER));

        assertThat(paymentRepository.existsByPaymentReferenceAndPaymentMode(
                "PAY-1", PaymentMode.BANK_TRANSFER)).isTrue();
    }

    /**
     * The core of fix #8: a credit-card paymentReference that happens to equal a future
     * bank-transfer paymentId must NOT be returned by the bank-transfer dedup query —
     * otherwise a real bank-transfer event would be silently dropped as a "duplicate".
     */
    @Test
    void exists_returnsFalse_whenReferenceMatchesButModeIsCreditCard() {
        em.persistAndFlush(payment("PAY-1", PaymentMode.CREDIT_CARD));

        assertThat(paymentRepository.existsByPaymentReferenceAndPaymentMode(
                "PAY-1", PaymentMode.BANK_TRANSFER)).isFalse();
    }

    @Test
    void exists_returnsFalse_whenReferenceDiffers() {
        em.persistAndFlush(payment("PAY-1", PaymentMode.BANK_TRANSFER));

        assertThat(paymentRepository.existsByPaymentReferenceAndPaymentMode(
                "PAY-2", PaymentMode.BANK_TRANSFER)).isFalse();
    }

    @Test
    void exists_picksMatchingRowWhenMultiplePaymentsArePresent() {
        em.persistAndFlush(payment("PAY-1", PaymentMode.CREDIT_CARD));
        em.persistAndFlush(payment("PAY-1", PaymentMode.BANK_TRANSFER));
        em.persistAndFlush(payment("PAY-2", PaymentMode.BANK_TRANSFER));

        assertThat(paymentRepository.existsByPaymentReferenceAndPaymentMode(
                "PAY-1", PaymentMode.BANK_TRANSFER)).isTrue();
        assertThat(paymentRepository.existsByPaymentReferenceAndPaymentMode(
                "PAY-3", PaymentMode.BANK_TRANSFER)).isFalse();
    }

    private static Payment payment(String reference, PaymentMode mode) {
        return Payment.builder()
                .reservationId(4145478L)
                .paymentMode(mode)
                .amount(new BigDecimal("100"))
                .paymentReference(reference)
                .build();
    }
}
