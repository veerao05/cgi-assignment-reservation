package com.cgi.reservation.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.cgi.reservation.models.Room;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

/**
 * Verifies the lookup side of {@link RoomRepository#findAndLock(int)}. The lock semantics
 * (a second transaction blocking on the row) need a multi-threaded integration test with
 * a real DB transaction manager — covered by the Testcontainers concurrency test, not here.
 */
@DataJpaTest
class RoomRepositoryTest {

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private TestEntityManager em;

    @Test
    void findAndLock_returnsRoom_whenPresent() {
        em.persistAndFlush(new Room(101));

        Optional<Room> result = roomRepository.findAndLock(101);

        assertThat(result).isPresent();
        assertThat(result.get().getRoomNumber()).isEqualTo(101);
    }

    @Test
    void findAndLock_returnsEmpty_whenAbsent() {
        Optional<Room> result = roomRepository.findAndLock(999);

        assertThat(result).isEmpty();
    }
}
