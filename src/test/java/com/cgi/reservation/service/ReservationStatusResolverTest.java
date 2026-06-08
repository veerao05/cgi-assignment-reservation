package com.cgi.reservation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.cgi.reservation.client.creditcard.CreditCardPaymentClient;
import com.cgi.reservation.client.creditcard.dto.CreditCardPaymentStatus;
import com.cgi.reservation.dto.ReservationRequest;
import com.cgi.reservation.exception.CreditCardPaymentRejectedException;
import com.cgi.reservation.exception.InvalidPaymentReferenceException;
import com.cgi.reservation.models.enums.PaymentMode;
import com.cgi.reservation.models.enums.ReservationStatus;
import com.cgi.reservation.models.enums.RoomSegment;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ReservationStatusResolverTest {

    private final CreditCardPaymentClient ccClient = mock(CreditCardPaymentClient.class);
    private final ReservationStatusResolver resolver = new ReservationStatusResolver(ccClient);

    @Test
    void cash_resolvesToConfirmed_withoutCallingCreditCardService() {
        assertThat(resolver.resolveStatus(request(PaymentMode.CASH, null)))
                .isEqualTo(ReservationStatus.CONFIRMED);
        verifyNoInteractions(ccClient);
    }

    @Test
    void bankTransfer_resolvesToPendingPayment_withoutCallingCreditCardService() {
        assertThat(resolver.resolveStatus(request(PaymentMode.BANK_TRANSFER, null)))
                .isEqualTo(ReservationStatus.PENDING_PAYMENT);
        verifyNoInteractions(ccClient);
    }

    @Test
    void creditCard_upstreamConfirmed_resolvesToConfirmed() {
        when(ccClient.getPaymentStatus("REF-1")).thenReturn(CreditCardPaymentStatus.CONFIRMED);
        assertThat(resolver.resolveStatus(request(PaymentMode.CREDIT_CARD, "REF-1")))
                .isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void creditCard_upstreamRejected_throwsRejectedException() {
        when(ccClient.getPaymentStatus("REF-1")).thenReturn(CreditCardPaymentStatus.REJECTED);
        assertThatThrownBy(() -> resolver.resolveStatus(request(PaymentMode.CREDIT_CARD, "REF-1")))
                .isInstanceOf(CreditCardPaymentRejectedException.class);
    }

    @Test
    void creditCard_nullReference_throwsInvalidReference_andDoesNotCallUpstream() {
        assertThatThrownBy(() -> resolver.resolveStatus(request(PaymentMode.CREDIT_CARD, null)))
                .isInstanceOf(InvalidPaymentReferenceException.class);
        verifyNoInteractions(ccClient);
    }

    @Test
    void creditCard_blankReference_throwsInvalidReference_andDoesNotCallUpstream() {
        assertThatThrownBy(() -> resolver.resolveStatus(request(PaymentMode.CREDIT_CARD, "   ")))
                .isInstanceOf(InvalidPaymentReferenceException.class);
        verifyNoInteractions(ccClient);
    }

    private static ReservationRequest request(PaymentMode mode, String paymentReference) {
        return new ReservationRequest(
                "Alice",
                101,
                LocalDate.of(2026, 6, 1),
                LocalDate.of(2026, 6, 2),
                RoomSegment.SMALL,
                mode,
                paymentReference);
    }
}
