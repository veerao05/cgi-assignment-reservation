package com.cgi.reservation.service;

import com.cgi.reservation.models.Room;
import com.cgi.reservation.repository.RoomRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ensures a row exists in the room table for a given room_number so the pessimistic
 * lock in ReservationService.rejectIfOverlapping has something to grab. Runs in its
 * own transaction (REQUIRES_NEW) so a unique-key collision from a concurrent
 * registration commits-or-rolls-back in isolation and never taints the caller's
 * transaction with rollback-only.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RoomRegistrationService {

    private final RoomRepository roomRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registerIfAbsent(int roomNumber) {
        if (roomRepository.existsById(roomNumber)) {
            return;
        }
        try {
            roomRepository.save(new Room(roomNumber));
            log.debug("Registered room {}", roomNumber);
        } catch (DataIntegrityViolationException ignored) {
            // Raced with a concurrent registration — the row exists now, which is all we need.
        }
    }
}
