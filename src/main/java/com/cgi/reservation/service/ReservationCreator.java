package com.cgi.reservation.service;

import com.cgi.reservation.dto.ReservationRequest;
import com.cgi.reservation.mapper.ReservationMapper;
import com.cgi.reservation.models.Reservation;
import com.cgi.reservation.models.enums.PaymentMode;
import com.cgi.reservation.models.enums.ReservationStatus;
import com.cgi.reservation.util.PricingUtil;

import java.math.BigDecimal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional unit of creating a reservation: acquire the per-room lock, verify
 * no overlap, persist the reservation, and write the up-front payment audit row
 * when applicable.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReservationCreator {

    private final ReservationService reservationService;
    private final PaymentService paymentService;
    private final ReservationMapper reservationMapper;

    @Transactional
    public Reservation create(ReservationRequest request, ReservationStatus status) {
        reservationService.rejectIfOverlapping(
                request.roomNumber(), request.startDate(), request.endDate());

        Reservation reservation = reservationMapper.toEntity(request);

        BigDecimal total = PricingUtil.totalAmount(
                request.startDate(), request.endDate(), request.roomSegment());
        reservation.setTotalAmount(total);
        reservation.setStatus(status);

        // CASH / CREDIT_CARD settle up-front; BANK_TRANSFER accrues later from Kafka events
        if (request.paymentMode() != PaymentMode.BANK_TRANSFER) {
            reservation.setAmountReceived(total);
        }

        Reservation saved = reservationService.save(reservation);

        if (request.paymentMode() != PaymentMode.BANK_TRANSFER) {
            paymentService.recordUpFrontPayment(
                    saved.getReservationId(), request.paymentMode(), total, request.paymentReference());
        }

        return saved;
    }
}
