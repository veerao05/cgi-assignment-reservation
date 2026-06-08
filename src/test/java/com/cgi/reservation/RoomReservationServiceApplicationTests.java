package com.cgi.reservation;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
// Don't have the @KafkaListener try to connect at context load — there's no broker during tests.
@TestPropertySource(properties = "spring.kafka.listener.auto-startup=false")
class RoomReservationServiceApplicationTests {

	@Test
	void contextLoads() {
	}

}
