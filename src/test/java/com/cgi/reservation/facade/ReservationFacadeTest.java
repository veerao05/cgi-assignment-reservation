package com.cgi.reservation.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.cgi.reservation.dto.ReservationRequest;
import com.cgi.reservation.dto.ReservationResponse;
import com.cgi.reservation.events.BankTransferPaymentEvent;
import com.cgi.reservation.exception.CreditCardPaymentRejectedException;
import com.cgi.reservation.exception.InvalidReservationException;
import com.cgi.reservation.mapper.ReservationMapper;
import com.cgi.reservation.models.Reservation;
import com.cgi.reservation.models.enums.PaymentMode;
import com.cgi.reservation.models.enums.ReservationStatus;
import com.cgi.reservation.models.enums.RoomSegment;
import com.cgi.reservation.service.PaymentService;
import com.cgi.reservation.service.ReservationCreator;
import com.cgi.reservation.service.ReservationService;
import com.cgi.reservation.service.ReservationStatusResolver;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class ReservationFacadeTest {

    private static final LocalDate START = LocalDate.of(2026, 6, 1);
    private static final LocalDate END = LocalDate.of(2026, 6, 3);
    private static final Long RES_ID = 4145478L;

    private final ReservationService reservationService = mock(ReservationService.class);
    private final PaymentService paymentService = mock(PaymentService.class);
    private final ReservationStatusResolver statusResolver = mock(ReservationStatusResolver.class);
    private final ReservationCreator reservationCreator = mock(ReservationCreator.class);
    private final ReservationMapper reservationMapper = mock(ReservationMapper.class);

    private final ReservationFacade facade = new ReservationFacade(
            reservationService, paymentService, statusResolver, reservationCreator, reservationMapper);

    // ── createReservation ────────────────────────────────────────────────────

    @Test
    void createReservation_cashHappyPath_returnsMappedResponse() {
        ReservationRequest request = request(PaymentMode.CASH, null);
        Reservation savedEntity = entity(RES_ID, ReservationStatus.CONFIRMED);
        ReservationResponse expected = new ReservationResponse("P4145478", ReservationStatus.CONFIRMED);

        when(statusResolver.resolveStatus(request)).thenReturn(ReservationStatus.CONFIRMED);
        when(reservationCreator.create(request, ReservationStatus.CONFIRMED)).thenReturn(savedEntity);
        when(reservationMapper.toResponse(savedEntity)).thenReturn(expected);

        ReservationResponse actual = facade.createReservation(request);

        assertThat(actual).isEqualTo(expected);
    }

    /**
     * Fix #4 invariant: status resolution (potentially a synchronous HTTP call for CREDIT_CARD)
     * must complete BEFORE the transactional persistence kicks off, so no DB connection is
     * held across the upstream round-trip.
     */
    @Test
    void createReservation_resolvesStatusBeforeCallingCreator() {
        ReservationRequest request = request(PaymentMode.CREDIT_CARD, "REF-1");
        when(statusResolver.resolveStatus(request)).thenReturn(ReservationStatus.CONFIRMED);
        when(reservationCreator.create(any(), any())).thenReturn(entity(RES_ID, ReservationStatus.CONFIRMED));
        when(reservationMapper.toResponse(any())).thenReturn(
                new ReservationResponse("P4145478", ReservationStatus.CONFIRMED));

        facade.createReservation(request);

        InOrder ordered = inOrder(statusResolver, reservationCreator, reservationMapper);
        ordered.verify(statusResolver).resolveStatus(request);
        ordered.verify(reservationCreator).create(request, ReservationStatus.CONFIRMED);
        ordered.verify(reservationMapper).toResponse(any());
    }

    @Test
    void createReservation_creditCardRejected_doesNotInvokeCreator() {
        ReservationRequest request = request(PaymentMode.CREDIT_CARD, "BAD-REF");
        when(statusResolver.resolveStatus(request))
                .thenThrow(new CreditCardPaymentRejectedException("rejected"));

        assertThatThrownBy(() -> facade.createReservation(request))
                .isInstanceOf(CreditCardPaymentRejectedException.class);

        verifyNoInteractions(reservationCreator, reservationMapper);
    }

    @Test
    void createReservation_invalidDuration_failsBeforeResolvingStatusOrPersisting() {
        // Reversed dates fail ReservationValidator.validateDuration synchronously.
        ReservationRequest invalid = new ReservationRequest(
                "Alice", 101, END, START,
                RoomSegment.SMALL, PaymentMode.CASH, null);

        assertThatThrownBy(() -> facade.createReservation(invalid))
                .isInstanceOf(InvalidReservationException.class);

        verifyNoInteractions(statusResolver, reservationCreator, reservationMapper);
    }

    // ── applyBankTransferPayment ─────────────────────────────────────────────

    @Test
    void applyBankTransferPayment_duplicate_returnsWithoutFurtherWork() {
        BankTransferPaymentEvent event = event("100");
        when(paymentService.isBankTransferProcessed("PAY-1")).thenReturn(true);

        facade.applyBankTransferPayment(RES_ID, event);

        verify(reservationService, never()).findById(any());
        verify(paymentService, never()).recordBankTransferPayment(any(), any());
    }

    @Test
    void applyBankTransferPayment_unknownReservation_dropsEventSilently() {
        BankTransferPaymentEvent event = event("100");
        when(paymentService.isBankTransferProcessed("PAY-1")).thenReturn(false);
        when(reservationService.findById(RES_ID)).thenReturn(Optional.empty());

        facade.applyBankTransferPayment(RES_ID, event);

        verify(paymentService, never()).recordBankTransferPayment(any(), any());
    }

    @Test
    void applyBankTransferPayment_fullyPaid_recordsPaymentAndFlipsStatusToConfirmed() {
        BankTransferPaymentEvent event = event("100");
        Reservation reservation = entity(RES_ID, ReservationStatus.PENDING_PAYMENT);
        reservation.setTotalAmount(new BigDecimal("100"));
        reservation.setAmountReceived(BigDecimal.ZERO);
        when(paymentService.isBankTransferProcessed("PAY-1")).thenReturn(false);
        when(reservationService.findById(RES_ID)).thenReturn(Optional.of(reservation));

        facade.applyBankTransferPayment(RES_ID, event);

        verify(paymentService).recordBankTransferPayment(RES_ID, event);
        assertThat(reservation.getAmountReceived()).isEqualByComparingTo("100");
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void applyBankTransferPayment_partialPayment_keepsStatusPending() {
        BankTransferPaymentEvent event = event("40");
        Reservation reservation = entity(RES_ID, ReservationStatus.PENDING_PAYMENT);
        reservation.setTotalAmount(new BigDecimal("100"));
        reservation.setAmountReceived(BigDecimal.ZERO);
        when(paymentService.isBankTransferProcessed("PAY-1")).thenReturn(false);
        when(reservationService.findById(RES_ID)).thenReturn(Optional.of(reservation));

        facade.applyBankTransferPayment(RES_ID, event);

        assertThat(reservation.getAmountReceived()).isEqualByComparingTo("40");
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.PENDING_PAYMENT);
    }

    // ── cancelUnpaidBankTransfer ────────────────────────────────────────────

    @Test
    void cancelUnpaidBankTransfer_reservationNotFound_returnsFalse() {
        when(reservationService.findById(RES_ID)).thenReturn(Optional.empty());

        assertThat(facade.cancelUnpaidBankTransfer(RES_ID)).isFalse();
    }

    @Test
    void cancelUnpaidBankTransfer_statusIsConfirmed_returnsFalse_andLeavesEntityUntouched() {
        Reservation reservation = entity(RES_ID, ReservationStatus.CONFIRMED);
        when(reservationService.findById(RES_ID)).thenReturn(Optional.of(reservation));

        assertThat(facade.cancelUnpaidBankTransfer(RES_ID)).isFalse();
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void cancelUnpaidBankTransfer_statusIsCancelled_returnsFalse() {
        Reservation reservation = entity(RES_ID, ReservationStatus.CANCELLED);
        when(reservationService.findById(RES_ID)).thenReturn(Optional.of(reservation));

        assertThat(facade.cancelUnpaidBankTransfer(RES_ID)).isFalse();
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
    }

    /**
     * Race scenario: a payment event arrived AFTER the auto-cancel candidate query ran but
     * BEFORE this transaction loaded the row. amountReceived now covers totalAmount even
     * though status is still PENDING_PAYMENT (the status flip is in another transaction
     * that hasn't committed yet, or this loader simply hasn't observed it). The re-check
     * inside cancelUnpaidBankTransfer must protect the paid booking from being cancelled.
     */
    @Test
    void cancelUnpaidBankTransfer_pendingButFullyPaidFromRace_returnsFalse_andLeavesEntityUntouched() {
        Reservation reservation = entity(RES_ID, ReservationStatus.PENDING_PAYMENT);
        reservation.setTotalAmount(new BigDecimal("100"));
        reservation.setAmountReceived(new BigDecimal("100"));
        when(reservationService.findById(RES_ID)).thenReturn(Optional.of(reservation));

        assertThat(facade.cancelUnpaidBankTransfer(RES_ID)).isFalse();
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.PENDING_PAYMENT);
    }

    @Test
    void cancelUnpaidBankTransfer_eligible_returnsTrue_andFlipsStatusToCancelled() {
        Reservation reservation = entity(RES_ID, ReservationStatus.PENDING_PAYMENT);
        reservation.setTotalAmount(new BigDecimal("100"));
        reservation.setAmountReceived(new BigDecimal("40"));
        when(reservationService.findById(RES_ID)).thenReturn(Optional.of(reservation));

        assertThat(facade.cancelUnpaidBankTransfer(RES_ID)).isTrue();
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
    }

    private static ReservationRequest request(PaymentMode mode, String paymentReference) {
        return new ReservationRequest(
                "Alice", 101, START, END,
                RoomSegment.SMALL, mode, paymentReference);
    }

    private static Reservation entity(Long id, ReservationStatus status) {
        return Reservation.builder()
                .reservationId(id)
                .customerName("Alice")
                .roomNumber(101)
                .roomSegment(RoomSegment.SMALL)
                .startDate(START)
                .endDate(END)
                .paymentMode(PaymentMode.BANK_TRANSFER)
                .status(status)
                .build();
    }

    private static BankTransferPaymentEvent event(String amount) {
        return new BankTransferPaymentEvent(
                "PAY-1", "ACC-1", new BigDecimal(amount), "1401541457 P4145478");
    }
}
