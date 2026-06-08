package com.cgi.reservation.repository;

import com.cgi.reservation.models.Room;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoomRepository extends JpaRepository<Room, Integer> {

    /**
     * SELECT ... FOR UPDATE on the room row. The caller MUST already be inside a
     * transaction; the lock is released when that transaction commits or rolls back.
     * Used by ReservationService.rejectIfOverlapping to serialize concurrent bookings
     * of the same room so the overlap check and the insert can't interleave.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Room r WHERE r.roomNumber = :roomNumber")
    Optional<Room> findAndLock(@Param("roomNumber") int roomNumber);
}
