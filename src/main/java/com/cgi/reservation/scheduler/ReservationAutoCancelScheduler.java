package com.cgi.reservation.scheduler;

import com.cgi.reservation.facade.ReservationFacade;
import com.cgi.reservation.service.ReservationService;

import java.time.LocalDate;
import java.util.List;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * automatically cancel a bank-transfer reservation when the full
 * amount has not been received by {@code daysBeforeStart} days before its start date.
 * <p>
 * Runs on a cron schedule (default: daily at 01:00). Each sweep finds the still-PENDING
 * bank-transfer reservations whose deadline has arrived — {@code startDate <= today + daysBeforeStart},
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReservationAutoCancelScheduler {

    private final ReservationService reservationService;
    private final ReservationFacade reservationFacade;

    /**
     * Payment must arrive at least this many days before the reservation start date.
     */
    @Value("${reservation.auto-cancel.days-before-start:2}")
    private long daysBeforeStart;

    @Scheduled(cron = "${reservation.auto-cancel.cron:0 0 1 * * *}")
    public void cancelUnpaidBankTransferReservations() {
        // startDate - daysBeforeStart <= today  <=>  startDate <= today + daysBeforeStart
        LocalDate cutoff = LocalDate.now().plusDays(daysBeforeStart);
        List<Long> candidates = reservationService.findIdsToAutoCancel(cutoff);

        if (candidates.isEmpty()) {
            log.debug("Auto-cancel sweep: no unpaid bank-transfer reservations past deadline (cutoff {})", cutoff);
            return;
        }

        log.info("Auto-cancel sweep: {} candidate bank-transfer reservation(s) past deadline (cutoff {})",
                candidates.size(), cutoff);

        int cancelled = 0;
        for (Long reservationId : candidates) {
            try {
                if (reservationFacade.cancelUnpaidBankTransfer(reservationId)) {
                    cancelled++;
                }
            } catch (RuntimeException ex) {
                // e.g. optimistic-lock clash with a concurrent payment event — log and continue;
                // the next sweep retries anything still eligible.
                log.warn("Auto-cancel failed for reservation {} — will retry next sweep: {}",
                        reservationId, ex.getMessage());
            }
        }
        log.info("Auto-cancel sweep complete: {} of {} candidate(s) cancelled", cancelled, candidates.size());
    }
}
