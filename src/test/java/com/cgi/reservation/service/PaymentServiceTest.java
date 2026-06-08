package com.cgi.reservation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.cgi.reservation.events.BankTransferPaymentEvent;
import com.cgi.reservation.models.Payment;
import com.cgi.reservation.models.enums.PaymentMode;
import com.cgi.reservation.repository.PaymentRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PaymentServiceTest {

    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final PaymentService paymentService = new PaymentService(paymentRepository);

    @Test
    void isBankTransferProcessed_nullPaymentId_shortCircuitsToFalse() {
        assertThat(paymentService.isBankTransferProcessed(null)).isFalse();
        verifyNoInteractions(paymentRepository);
    }

    @Test
    void isBankTransferProcessed_queriesScopedByBankTransferMode() {
        when(paymentRepository.existsByPaymentReferenceAndPaymentMode("PAY-1", PaymentMode.BANK_TRANSFER))
                .thenReturn(true);

        assertThat(paymentService.isBankTransferProcessed("PAY-1")).isTrue();
        verify(paymentRepository).existsByPaymentReferenceAndPaymentMode("PAY-1", PaymentMode.BANK_TRANSFER);
    }

    @Test
    void recordUpFrontPayment_persistsPaymentWithSuppliedFields() {
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));
        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);

        paymentService.recordUpFrontPayment(4145478L, PaymentMode.CREDIT_CARD,
                new BigDecimal("250.00"), "CC-REF-1");

        verify(paymentRepository).save(captor.capture());
        Payment saved = captor.getValue();
        assertThat(saved.getReservationId()).isEqualTo(4145478L);
        assertThat(saved.getPaymentMode()).isEqualTo(PaymentMode.CREDIT_CARD);
        assertThat(saved.getAmount()).isEqualByComparingTo("250.00");
        assertThat(saved.getPaymentReference()).isEqualTo("CC-REF-1");
        assertThat(saved.getDebtorAccountNumber()).isNull();
        assertThat(saved.getTransactionDescription()).isNull();
    }

    @Test
    void recordBankTransferPayment_persistsPaymentBuiltFromEvent() {
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));
        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        BankTransferPaymentEvent event = new BankTransferPaymentEvent(
                "PAY-99", "ACC-1", new BigDecimal("75.50"), "1401541457 P4145478");

        paymentService.recordBankTransferPayment(4145478L, event);

        verify(paymentRepository).save(captor.capture());
        Payment saved = captor.getValue();
        assertThat(saved.getReservationId()).isEqualTo(4145478L);
        assertThat(saved.getPaymentMode()).isEqualTo(PaymentMode.BANK_TRANSFER);
        assertThat(saved.getAmount()).isEqualByComparingTo("75.50");
        assertThat(saved.getPaymentReference()).isEqualTo("PAY-99");
        assertThat(saved.getDebtorAccountNumber()).isEqualTo("ACC-1");
        assertThat(saved.getTransactionDescription()).isEqualTo("1401541457 P4145478");
    }
}
