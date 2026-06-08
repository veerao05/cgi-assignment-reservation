package com.cgi.reservation.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cgi.reservation.facade.ReservationFacade;
import com.cgi.reservation.service.ReservationService;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

class ReservationAutoCancelSchedulerTest {

    private final ReservationService reservationService = mock(ReservationService.class);
    private final ReservationFacade reservationFacade = mock(ReservationFacade.class);
    private final ReservationAutoCancelScheduler scheduler = new ReservationAutoCancelScheduler(
            reservationService, reservationFacade);

    @BeforeEach
    void setDaysBeforeStart() {
        // @Value field would otherwise be 0 in a unit-test instantiation.
        ReflectionTestUtils.setField(scheduler, "daysBeforeStart", 2L);
    }

    @Test
    void noCandidates_doesNotInvokeFacade() {
        when(reservationService.findIdsToAutoCancel(any())).thenReturn(List.of());

        scheduler.cancelUnpaidBankTransferReservations();

        verify(reservationFacade, never()).cancelUnpaidBankTransfer(any());
    }

    @Test
    void eachCandidate_isPassedToFacadeIndividually_inListOrder() {
        when(reservationService.findIdsToAutoCancel(any())).thenReturn(List.of(1L, 2L, 3L));
        when(reservationFacade.cancelUnpaidBankTransfer(any())).thenReturn(true);

        scheduler.cancelUnpaidBankTransferReservations();

        InOrder ordered = inOrder(reservationFacade);
        ordered.verify(reservationFacade).cancelUnpaidBankTransfer(1L);
        ordered.verify(reservationFacade).cancelUnpaidBankTransfer(2L);
        ordered.verify(reservationFacade).cancelUnpaidBankTransfer(3L);
    }

    /**
     * Batch resilience: a single optimistic-lock clash or DB hiccup on one row must NOT
     * abort the rest of the sweep. The next sweep can retry anything still eligible, but
     * we don't want one bad row to skip dozens of valid cancellations on its right.
     */
    @Test
    void oneFacadeFailure_doesNotAbortRemainingCandidates() {
        when(reservationService.findIdsToAutoCancel(any())).thenReturn(List.of(1L, 2L, 3L));
        when(reservationFacade.cancelUnpaidBankTransfer(1L)).thenReturn(true);
        when(reservationFacade.cancelUnpaidBankTransfer(2L))
                .thenThrow(new RuntimeException("optimistic-lock clash"));
        when(reservationFacade.cancelUnpaidBankTransfer(3L)).thenReturn(true);

        scheduler.cancelUnpaidBankTransferReservations();

        verify(reservationFacade).cancelUnpaidBankTransfer(1L);
        verify(reservationFacade).cancelUnpaidBankTransfer(2L);
        verify(reservationFacade).cancelUnpaidBankTransfer(3L);
    }

    @Test
    void cutoffPassedToService_isTodayPlusConfiguredDaysBeforeStart() {
        ReflectionTestUtils.setField(scheduler, "daysBeforeStart", 7L);
        when(reservationService.findIdsToAutoCancel(any())).thenReturn(List.of());

        scheduler.cancelUnpaidBankTransferReservations();

        ArgumentCaptor<LocalDate> cutoff = ArgumentCaptor.forClass(LocalDate.class);
        verify(reservationService).findIdsToAutoCancel(cutoff.capture());
        assertThat(cutoff.getValue()).isEqualTo(LocalDate.now().plusDays(7));
    }
}
