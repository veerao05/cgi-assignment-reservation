package com.cgi.reservation.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cgi.reservation.models.Room;
import com.cgi.reservation.repository.RoomRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class RoomRegistrationServiceTest {

    private final RoomRepository roomRepository = mock(RoomRepository.class);
    private final RoomRegistrationService service = new RoomRegistrationService(roomRepository);

    @Test
    void registerIfAbsent_roomAlreadyExists_skipsSave() {
        when(roomRepository.existsById(101)).thenReturn(true);

        service.registerIfAbsent(101);

        verify(roomRepository).existsById(101);
        verify(roomRepository, never()).save(any());
    }

    @Test
    void registerIfAbsent_roomMissing_persistsNewRoom() {
        when(roomRepository.existsById(101)).thenReturn(false);
        when(roomRepository.save(any(Room.class))).thenAnswer(i -> i.getArgument(0));

        service.registerIfAbsent(101);

        verify(roomRepository).save(any(Room.class));
    }

    /**
     * The race: two requests for a brand-new room both see existsById = false, both call save,
     * one wins, the other gets a unique-key violation. The losing call should treat this as
     * "the row exists now" — that's all we need — not propagate the exception to its caller.
     */
    @Test
    void registerIfAbsent_concurrentRegistrationRace_swallowsConstraintViolation() {
        when(roomRepository.existsById(101)).thenReturn(false);
        when(roomRepository.save(any(Room.class)))
                .thenThrow(new DataIntegrityViolationException("unique key violation"));

        assertThatCode(() -> service.registerIfAbsent(101)).doesNotThrowAnyException();
    }
}
