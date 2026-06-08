package com.cgi.reservation.facade;

import com.cgi.reservation.dto.ReservationRequest;
import com.cgi.reservation.dto.ReservationResponse;
import com.cgi.reservation.events.BankTransferPaymentEvent;
import com.cgi.reservation.mapper.ReservationMapper;
import com.cgi.reservation.models.Reservation;
import com.cgi.reservation.models.enums.ReservationStatus;
import com.cgi.reservation.service.PaymentService;
import com.cgi.reservation.service.ReservationCreator;
import com.cgi.reservation.service.ReservationService;
import com.cgi.reservation.service.ReservationStatusResolver;
import com.cgi.reservation.util.ReservationValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use-case entry point for reservation operations. Orchestrates the per-table services
 * (ReservationService, PaymentService) plus payment-status resolution.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReservationFacade {

    private final ReservationService reservationService;
    private final PaymentService paymentService;
    private final ReservationStatusResolver statusResolver;
    private final ReservationCreator reservationCreator;
    private final ReservationMapper reservationMapper;

    /**
     * Creates a new booking. Behavior splits on payment mode: cash confirms on the spot,
     * credit-card hits the upstream service synchronously (and throws on rejection),
     * bank-transfer is parked as PENDING_PAYMENT for the Kafka consumer to confirm later.
     */
    public ReservationResponse createReservation(ReservationRequest request) {
        log.info("Creating reservation: customer='{}', room={}, paymentMode={}",
                request.customerName(), request.roomNumber(), request.paymentMode());

        ReservationValidator.validateDuration(request.startDate(), request.endDate());

        // External status resolution (HTTP for CREDIT_CARD) runs with no DB connection
        // held. Throws on rejection / upstream outage before any DB transaction opens.
        ReservationStatus status = statusResolver.resolveStatus(request);

        Reservation saved = reservationCreator.create(request, status);

        log.info("Reservation {} created with status {}", saved.getReservationId(), saved.getStatus());
        return reservationMapper.toResponse(saved);
    }

    /**
     * Applies one bank-transfer payment event to its reservation: dedup, look up the
     * reservation, record the audit row, and accrue the amount (flipping status to
     * CONFIRMED if fully paid).
     */
    @Transactional
    public void applyBankTransferPayment(Long reservationId, BankTransferPaymentEvent event) {
        if (paymentService.isBankTransferProcessed(event.paymentId())) {
            log.info("Duplicate payment event {} — already processed, skipping", event.paymentId());
            return;
        }

        Reservation reservation = reservationService.findById(reservationId).orElse(null);
        if (reservation == null) {
            log.warn("Reservation {} not found for paymentId={} — dropping event",
                    reservationId, event.paymentId());
            return;
        }

        paymentService.recordBankTransferPayment(reservationId, event);
        reservation.applyPaymentReceived(event.amountReceived());
        log.info("Reservation {} accrued {} (now {} of {}, status {})",
                reservationId, event.amountReceived(), reservation.getAmountReceived(),
                reservation.getTotalAmount(), reservation.getStatus());
    }

    /**
     * Cancels a single bank-transfer reservation that was never paid in time
     */
    @Transactional
    public boolean cancelUnpaidBankTransfer(Long reservationId) {
        Reservation reservation = reservationService.findById(reservationId).orElse(null);
        if (reservation == null) {
            log.warn("Reservation {} not found for auto-cancel — skipping", reservationId);
            return false;
        }
        if (reservation.getStatus() != ReservationStatus.PENDING_PAYMENT || reservation.isFullyPaid()) {
            log.debug("Reservation {} no longer eligible for auto-cancel (status={}, fullyPaid={}) — skipping",
                    reservationId, reservation.getStatus(), reservation.isFullyPaid());
            return false;
        }

        reservation.cancel();
        log.info("Auto-cancelled reservation {}: bank-transfer payment not received by deadline "
                        + "(received {} of {}, start {})",
                reservationId, reservation.getAmountReceived(), reservation.getTotalAmount(),
                reservation.getStartDate());
        return true;
    }
}
