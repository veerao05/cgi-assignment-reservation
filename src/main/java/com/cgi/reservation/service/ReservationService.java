package com.cgi.reservation.service;

import com.cgi.reservation.exception.InvalidReservationException;
import com.cgi.reservation.models.Reservation;
import com.cgi.reservation.repository.ReservationRepository;
import com.cgi.reservation.repository.RoomRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Owns the reservation table. Pure data-access + reservation-specific rules
 * (overlap detection). Orchestration across payments lives in ReservationFacade.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReservationService {

    private final ReservationRepository reservationRepository;
    private final RoomRepository roomRepository;
    private final RoomRegistrationService roomRegistrationService;

    public Reservation save(Reservation reservation) {
        return reservationRepository.save(reservation);
    }

    public Optional<Reservation> findById(Long reservationId) {
        return reservationRepository.findById(reservationId);
    }

    /**
     * Candidate ids for the auto-cancel job: bank-transfer reservations still in PENDING_PAYMENT
     * whose payment deadline ({@code cutoff = today + daysBeforeStart}) has been reached.
     */
    public List<Long> findIdsToAutoCancel(LocalDate cutoff) {
        return reservationRepository.findIdsToAutoCancel(cutoff);
    }

    /**
     * Acquires a pessimistic write lock on the room, then throws if any non-CANCELLED
     * reservation overlaps the requested [{@code startDate}, {@code endDate}) interval.
     * End date is exclusive — checkout day may equal the next booking's check-in day.
     */
    public void rejectIfOverlapping(int roomNumber, LocalDate startDate, LocalDate endDate) {
        roomRegistrationService.registerIfAbsent(roomNumber);
        roomRepository.findAndLock(roomNumber)
                .orElseThrow(() -> new IllegalStateException(
                        "Room " + roomNumber + " missing after registration"));

        if (reservationRepository.existsOverlap(roomNumber, startDate, endDate)) {
            throw new InvalidReservationException(
                    "Room " + roomNumber
                            + " is already booked for an overlapping date range");
        }
    }
}
