package com.cgi.reservation.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.cgi.reservation.models.Reservation;
import com.cgi.reservation.models.enums.PaymentMode;
import com.cgi.reservation.models.enums.ReservationStatus;
import com.cgi.reservation.models.enums.RoomSegment;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

@DataJpaTest
class ReservationRepositoryTest {

    private static final int ROOM = 101;
    private static final LocalDate START = LocalDate.of(2026, 6, 10);
    private static final LocalDate END = LocalDate.of(2026, 6, 15);

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private TestEntityManager em;

    @BeforeEach
    void seedExistingReservation() {
        em.persistAndFlush(reservation(ROOM, START, END, ReservationStatus.CONFIRMED));
    }

    @Test
    void noOverlap_whenNewRangeFullyBefore() {
        assertThat(reservationRepository.existsOverlap(ROOM, START.minusDays(5), START.minusDays(1)))
                .isFalse();
    }

    @Test
    void noOverlap_whenNewRangeFullyAfter() {
        assertThat(reservationRepository.existsOverlap(ROOM, END.plusDays(1), END.plusDays(5)))
                .isFalse();
    }

    @Test
    void noOverlap_whenNewStartEqualsExistingEnd() {
        // documented invariant: end date is exclusive, so checkout day == next check-in is allowed
        assertThat(reservationRepository.existsOverlap(ROOM, END, END.plusDays(3)))
                .isFalse();
    }

    @Test
    void noOverlap_whenNewEndEqualsExistingStart() {
        assertThat(reservationRepository.existsOverlap(ROOM, START.minusDays(3), START))
                .isFalse();
    }

    @Test
    void overlap_whenNewRangeContainedInExisting() {
        assertThat(reservationRepository.existsOverlap(ROOM, START.plusDays(1), END.minusDays(1)))
                .isTrue();
    }

    @Test
    void overlap_whenExistingContainedInNewRange() {
        assertThat(reservationRepository.existsOverlap(ROOM, START.minusDays(2), END.plusDays(2)))
                .isTrue();
    }

    @Test
    void overlap_whenNewRangeStraddlesEnd() {
        assertThat(reservationRepository.existsOverlap(ROOM, END.minusDays(1), END.plusDays(3)))
                .isTrue();
    }

    @Test
    void overlap_whenNewRangeStraddlesStart() {
        assertThat(reservationRepository.existsOverlap(ROOM, START.minusDays(3), START.plusDays(1)))
                .isTrue();
    }

    @Test
    void overlap_whenIdenticalDates() {
        assertThat(reservationRepository.existsOverlap(ROOM, START, END))
                .isTrue();
    }

    @Test
    void noOverlap_whenDifferentRoom() {
        assertThat(reservationRepository.existsOverlap(999, START, END))
                .isFalse();
    }

    @Test
    void noOverlap_whenExistingReservationIsCancelled() {
        em.persistAndFlush(reservation(202, START, END, ReservationStatus.CANCELLED));
        assertThat(reservationRepository.existsOverlap(202, START, END))
                .isFalse();
    }

    // ── findIdsToAutoCancel ──────────────────────────────────────────────────

    private static final LocalDate AUTO_CANCEL_CUTOFF = LocalDate.of(2099, 1, 10);

    @Test
    void findIdsToAutoCancel_includesPendingBankTransferOnOrBeforeCutoff() {
        Reservation candidate = em.persistAndFlush(
                bankTransferReservation(202, AUTO_CANCEL_CUTOFF.minusDays(2), ReservationStatus.PENDING_PAYMENT));

        List<Long> ids = reservationRepository.findIdsToAutoCancel(AUTO_CANCEL_CUTOFF);

        assertThat(ids).containsExactly(candidate.getReservationId());
    }

    @Test
    void findIdsToAutoCancel_includesReservationStartingExactlyOnCutoff() {
        Reservation candidate = em.persistAndFlush(
                bankTransferReservation(202, AUTO_CANCEL_CUTOFF, ReservationStatus.PENDING_PAYMENT));

        List<Long> ids = reservationRepository.findIdsToAutoCancel(AUTO_CANCEL_CUTOFF);

        assertThat(ids).containsExactly(candidate.getReservationId());
    }

    @Test
    void findIdsToAutoCancel_excludesReservationStartingAfterCutoff() {
        em.persistAndFlush(
                bankTransferReservation(202, AUTO_CANCEL_CUTOFF.plusDays(1), ReservationStatus.PENDING_PAYMENT));

        assertThat(reservationRepository.findIdsToAutoCancel(AUTO_CANCEL_CUTOFF)).isEmpty();
    }

    @Test
    void findIdsToAutoCancel_excludesConfirmedReservation() {
        em.persistAndFlush(
                bankTransferReservation(202, AUTO_CANCEL_CUTOFF.minusDays(2), ReservationStatus.CONFIRMED));

        assertThat(reservationRepository.findIdsToAutoCancel(AUTO_CANCEL_CUTOFF)).isEmpty();
    }

    @Test
    void findIdsToAutoCancel_excludesCancelledReservation() {
        em.persistAndFlush(
                bankTransferReservation(202, AUTO_CANCEL_CUTOFF.minusDays(2), ReservationStatus.CANCELLED));

        assertThat(reservationRepository.findIdsToAutoCancel(AUTO_CANCEL_CUTOFF)).isEmpty();
    }

    @Test
    void findIdsToAutoCancel_excludesNonBankTransferEvenWhenPending() {
        // CASH/CREDIT_CARD bookings settle up-front; only BANK_TRANSFER can sit unpaid
        em.persistAndFlush(
                reservation(202, AUTO_CANCEL_CUTOFF.minusDays(2), AUTO_CANCEL_CUTOFF.plusDays(1),
                        ReservationStatus.PENDING_PAYMENT));

        assertThat(reservationRepository.findIdsToAutoCancel(AUTO_CANCEL_CUTOFF)).isEmpty();
    }

    private static Reservation bankTransferReservation(int room, LocalDate start, ReservationStatus status) {
        return Reservation.builder()
                .customerName("Test")
                .roomNumber(room)
                .roomSegment(RoomSegment.SMALL)
                .startDate(start)
                .endDate(start.plusDays(2))
                .paymentMode(PaymentMode.BANK_TRANSFER)
                .status(status)
                .totalAmount(new BigDecimal("100"))
                .amountReceived(BigDecimal.ZERO)
                .build();
    }

    private static Reservation reservation(int room, LocalDate start, LocalDate end, ReservationStatus status) {
        return Reservation.builder()
                .customerName("Test")
                .roomNumber(room)
                .roomSegment(RoomSegment.SMALL)
                .startDate(start)
                .endDate(end)
                .paymentMode(PaymentMode.CASH)
                .status(status)
                .totalAmount(new BigDecimal("100"))
                .amountReceived(BigDecimal.ZERO)
                .build();
    }
}
