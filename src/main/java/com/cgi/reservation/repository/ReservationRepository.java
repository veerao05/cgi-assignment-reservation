package com.cgi.reservation.repository;

import com.cgi.reservation.models.Reservation;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    /**
     * True if any non-CANCELLED reservation for the room has a date interval that overlaps
     * [{@code startDate}, {@code endDate}). End date is exclusive — checkout day equals next
     * booking's check-in day is allowed.
     */
    @Query("""
            SELECT CASE WHEN COUNT(r) > 0 THEN TRUE ELSE FALSE END
            FROM Reservation r
            WHERE r.roomNumber = :roomNumber
              AND r.status <> com.cgi.reservation.models.enums.ReservationStatus.CANCELLED
              AND r.startDate < :endDate
              AND r.endDate > :startDate
            """)
    boolean existsOverlap(@Param("roomNumber") int roomNumber,
                          @Param("startDate") LocalDate startDate,
                          @Param("endDate") LocalDate endDate);

    /**
     * Ids of bank-transfer reservations still awaiting payment whose start date is on or before
     * {@code cutoff} — i.e. the "pay by N days before start" deadline has arrived or passed
     * (caller passes {@code cutoff = today + N}). Drives the auto-cancel job.

     */
    @Query("""
            SELECT r.reservationId
            FROM Reservation r
            WHERE r.status = com.cgi.reservation.models.enums.ReservationStatus.PENDING_PAYMENT
              AND r.paymentMode = com.cgi.reservation.models.enums.PaymentMode.BANK_TRANSFER
              AND r.startDate <= :cutoff
            """)
    List<Long> findIdsToAutoCancel(@Param("cutoff") LocalDate cutoff);
}
