package com.cgi.reservation.models;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cgi.reservation.models.enums.PaymentMode;
import com.cgi.reservation.models.enums.ReservationStatus;
import com.cgi.reservation.models.enums.RoomSegment;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ReservationTest {

    @Test
    void applyPaymentReceived_nullAmount_throwsIllegalArgument() {
        Reservation r = pendingReservation("100");
        assertThatThrownBy(() -> r.applyPaymentReceived(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positive");
    }

    @Test
    void applyPaymentReceived_zeroAmount_throwsIllegalArgument() {
        Reservation r = pendingReservation("100");
        assertThatThrownBy(() -> r.applyPaymentReceived(BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void applyPaymentReceived_negativeAmount_throwsIllegalArgument() {
        Reservation r = pendingReservation("100");
        assertThatThrownBy(() -> r.applyPaymentReceived(new BigDecimal("-1")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void applyPaymentReceived_partial_keepsStatusPending() {
        Reservation r = pendingReservation("100");
        r.applyPaymentReceived(new BigDecimal("40"));
        assertThat(r.getAmountReceived()).isEqualByComparingTo("40");
        assertThat(r.getStatus()).isEqualTo(ReservationStatus.PENDING_PAYMENT);
    }

    @Test
    void applyPaymentReceived_reachesExactTotal_flipsToConfirmed() {
        Reservation r = pendingReservation("100");
        r.applyPaymentReceived(new BigDecimal("100"));
        assertThat(r.isFullyPaid()).isTrue();
        assertThat(r.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void applyPaymentReceived_overshootsTotal_flipsToConfirmed() {
        Reservation r = pendingReservation("100");
        r.applyPaymentReceived(new BigDecimal("150"));
        assertThat(r.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void applyPaymentReceived_alreadyConfirmed_doesNotTransitionAgain() {
        Reservation r = pendingReservation("100");
        r.setStatus(ReservationStatus.CONFIRMED);
        r.applyPaymentReceived(new BigDecimal("100"));
        assertThat(r.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void isFullyPaid_underPaid_false() {
        Reservation r = pendingReservation("100");
        r.setAmountReceived(new BigDecimal("99"));
        assertThat(r.isFullyPaid()).isFalse();
    }

    @Test
    void isFullyPaid_exactlyPaid_true() {
        Reservation r = pendingReservation("100");
        r.setAmountReceived(new BigDecimal("100"));
        assertThat(r.isFullyPaid()).isTrue();
    }

    @Test
    void isFullyPaid_overPaid_true() {
        Reservation r = pendingReservation("100");
        r.setAmountReceived(new BigDecimal("200"));
        assertThat(r.isFullyPaid()).isTrue();
    }

    @Test
    void cancel_flipsStatusToCancelled() {
        Reservation r = pendingReservation("100");
        r.cancel();
        assertThat(r.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
    }

    private static Reservation pendingReservation(String totalAmount) {
        return Reservation.builder()
                .customerName("Alice")
                .roomNumber(101)
                .roomSegment(RoomSegment.SMALL)
                .startDate(LocalDate.of(2026, 6, 1))
                .endDate(LocalDate.of(2026, 6, 2))
                .paymentMode(PaymentMode.BANK_TRANSFER)
                .status(ReservationStatus.PENDING_PAYMENT)
                .totalAmount(new BigDecimal(totalAmount))
                .amountReceived(BigDecimal.ZERO)
                .build();
    }
}
