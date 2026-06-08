package com.cgi.reservation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cgi.reservation.exception.InvalidReservationException;
import com.cgi.reservation.models.Reservation;
import com.cgi.reservation.models.Room;
import com.cgi.reservation.repository.ReservationRepository;
import com.cgi.reservation.repository.RoomRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class ReservationServiceTest {

    private static final int ROOM = 101;
    private static final LocalDate START = LocalDate.of(2026, 6, 1);
    private static final LocalDate END = LocalDate.of(2026, 6, 5);

    private final ReservationRepository reservationRepository = mock(ReservationRepository.class);
    private final RoomRepository roomRepository = mock(RoomRepository.class);
    private final RoomRegistrationService roomRegistrationService = mock(RoomRegistrationService.class);
    private final ReservationService reservationService = new ReservationService(
            reservationRepository, roomRepository, roomRegistrationService);

    @Test
    void save_delegatesToRepository() {
        Reservation r = Reservation.builder().build();
        when(reservationRepository.save(r)).thenReturn(r);

        assertThat(reservationService.save(r)).isSameAs(r);
        verify(reservationRepository).save(r);
    }

    @Test
    void findById_delegatesToRepository() {
        Reservation r = Reservation.builder().build();
        when(reservationRepository.findById(123L)).thenReturn(Optional.of(r));

        assertThat(reservationService.findById(123L)).contains(r);
    }

    @Test
    void rejectIfOverlapping_registersThenLocksThenChecks_inOrder() {
        when(roomRepository.findAndLock(ROOM)).thenReturn(Optional.of(new Room(ROOM)));
        when(reservationRepository.existsOverlap(ROOM, START, END)).thenReturn(false);

        reservationService.rejectIfOverlapping(ROOM, START, END);

        InOrder ordered = inOrder(roomRegistrationService, roomRepository, reservationRepository);
        ordered.verify(roomRegistrationService).registerIfAbsent(ROOM);
        ordered.verify(roomRepository).findAndLock(ROOM);
        ordered.verify(reservationRepository).existsOverlap(ROOM, START, END);
    }

    @Test
    void rejectIfOverlapping_throwsInvalidReservation_whenOverlapExists() {
        when(roomRepository.findAndLock(ROOM)).thenReturn(Optional.of(new Room(ROOM)));
        when(reservationRepository.existsOverlap(ROOM, START, END)).thenReturn(true);

        assertThatThrownBy(() -> reservationService.rejectIfOverlapping(ROOM, START, END))
                .isInstanceOf(InvalidReservationException.class)
                .hasMessageContaining("overlapping");
    }

    @Test
    void rejectIfOverlapping_throwsIllegalState_whenLockReturnsEmpty() {
        // Should never happen after registerIfAbsent — defensive bug-catcher.
        when(roomRepository.findAndLock(ROOM)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reservationService.rejectIfOverlapping(ROOM, START, END))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("missing after registration");
    }

    @Test
    void rejectIfOverlapping_doesNotThrow_whenNoOverlap() {
        when(roomRepository.findAndLock(ROOM)).thenReturn(Optional.of(new Room(ROOM)));
        when(reservationRepository.existsOverlap(ROOM, START, END)).thenReturn(false);

        reservationService.rejectIfOverlapping(ROOM, START, END);
    }

    @Test
    void findIdsToAutoCancel_delegatesToRepository() {
        LocalDate cutoff = LocalDate.of(2099, 1, 10);
        when(reservationRepository.findIdsToAutoCancel(cutoff))
                .thenReturn(List.of(4145478L, 4145479L));

        assertThat(reservationService.findIdsToAutoCancel(cutoff))
                .containsExactly(4145478L, 4145479L);
        verify(reservationRepository).findIdsToAutoCancel(cutoff);
    }
}
