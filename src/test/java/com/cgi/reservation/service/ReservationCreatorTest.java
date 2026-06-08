package com.cgi.reservation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cgi.reservation.dto.ReservationRequest;
import com.cgi.reservation.mapper.ReservationMapper;
import com.cgi.reservation.models.Reservation;
import com.cgi.reservation.models.enums.PaymentMode;
import com.cgi.reservation.models.enums.ReservationStatus;
import com.cgi.reservation.models.enums.RoomSegment;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class ReservationCreatorTest {

    private static final LocalDate START = LocalDate.of(2026, 6, 1);
    private static final LocalDate END = LocalDate.of(2026, 6, 3);   // 2 nights × SMALL (100) = 200

    private final ReservationService reservationService = mock(ReservationService.class);
    private final PaymentService paymentService = mock(PaymentService.class);
    private final ReservationMapper reservationMapper = mock(ReservationMapper.class);
    private final ReservationCreator creator = new ReservationCreator(
            reservationService, paymentService, reservationMapper);

    @Test
    void create_cash_setsTotalAndAmountReceived_recordsUpFrontPayment() {
        ReservationRequest request = request(PaymentMode.CASH, null);
        when(reservationMapper.toEntity(request)).thenReturn(blankEntity());
        when(reservationService.save(any(Reservation.class))).thenAnswer(i -> {
            Reservation r = i.getArgument(0);
            r.setReservationId(4145478L);
            return r;
        });

        Reservation saved = creator.create(request, ReservationStatus.CONFIRMED);

        assertThat(saved.getReservationId()).isEqualTo(4145478L);
        assertThat(saved.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(saved.getTotalAmount()).isEqualByComparingTo("200");
        assertThat(saved.getAmountReceived()).isEqualByComparingTo("200");
        verify(paymentService).recordUpFrontPayment(4145478L, PaymentMode.CASH,
                new BigDecimal("200"), null);
    }

    @Test
    void create_creditCard_setsAmountReceivedAndRecordsPaymentWithReference() {
        ReservationRequest request = request(PaymentMode.CREDIT_CARD, "CC-REF-1");
        when(reservationMapper.toEntity(request)).thenReturn(blankEntity());
        when(reservationService.save(any(Reservation.class))).thenAnswer(i -> {
            Reservation r = i.getArgument(0);
            r.setReservationId(4145479L);
            return r;
        });

        Reservation saved = creator.create(request, ReservationStatus.CONFIRMED);

        assertThat(saved.getAmountReceived()).isEqualByComparingTo("200");
        verify(paymentService).recordUpFrontPayment(4145479L, PaymentMode.CREDIT_CARD,
                new BigDecimal("200"), "CC-REF-1");
    }

    @Test
    void create_bankTransfer_leavesAmountReceivedAtZero_doesNotRecordUpFrontPayment() {
        ReservationRequest request = request(PaymentMode.BANK_TRANSFER, null);
        when(reservationMapper.toEntity(request)).thenReturn(blankEntity());
        when(reservationService.save(any(Reservation.class))).thenAnswer(i -> i.getArgument(0));

        Reservation saved = creator.create(request, ReservationStatus.PENDING_PAYMENT);

        assertThat(saved.getStatus()).isEqualTo(ReservationStatus.PENDING_PAYMENT);
        assertThat(saved.getTotalAmount()).isEqualByComparingTo("200");
        // Bank-transfer accrues amounts later from Kafka events — stays at the builder default ZERO
        assertThat(saved.getAmountReceived()).isEqualByComparingTo("0");
        verify(paymentService, never()).recordUpFrontPayment(any(), any(), any(), any());
    }

    @Test
    void create_acquiresLockBeforeSave() {
        ReservationRequest request = request(PaymentMode.CASH, null);
        when(reservationMapper.toEntity(request)).thenReturn(blankEntity());
        when(reservationService.save(any(Reservation.class))).thenAnswer(i -> i.getArgument(0));

        creator.create(request, ReservationStatus.CONFIRMED);

        InOrder ordered = inOrder(reservationService);
        ordered.verify(reservationService).rejectIfOverlapping(101, START, END);
        ordered.verify(reservationService).save(any(Reservation.class));
    }

    private static ReservationRequest request(PaymentMode mode, String paymentReference) {
        return new ReservationRequest(
                "Alice", 101, START, END,
                RoomSegment.SMALL, mode, paymentReference);
    }

    private static Reservation blankEntity() {
        return Reservation.builder()
                .customerName("Alice")
                .roomNumber(101)
                .roomSegment(RoomSegment.SMALL)
                .startDate(START)
                .endDate(END)
                .build();
    }
}
