package com.cgi.reservation.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.cgi.reservation.dto.ReservationRequest;
import com.cgi.reservation.dto.ReservationResponse;
import com.cgi.reservation.models.Reservation;
import com.cgi.reservation.models.enums.PaymentMode;
import com.cgi.reservation.models.enums.ReservationStatus;
import com.cgi.reservation.models.enums.RoomSegment;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class ReservationMapperTest {

    private final ReservationMapper mapper = Mappers.getMapper(ReservationMapper.class);

    @Test
    void toResponse_prependsPPrefixToReservationId() {
        Reservation r = Reservation.builder()
                .reservationId(4145478L)
                .status(ReservationStatus.CONFIRMED)
                .build();

        ReservationResponse response = mapper.toResponse(r);

        assertThat(response.reservationId()).isEqualTo("P4145478");
        assertThat(response.status()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void toResponse_nullReservationId_returnsNull() {
        Reservation r = Reservation.builder()
                .status(ReservationStatus.PENDING_PAYMENT)
                .build();

        ReservationResponse response = mapper.toResponse(r);

        assertThat(response.reservationId()).isNull();
        assertThat(response.status()).isEqualTo(ReservationStatus.PENDING_PAYMENT);
    }

    @Test
    void toEntity_copiesRequestFieldsAndLeavesPersistenceFieldsUnset() {
        ReservationRequest request = new ReservationRequest(
                "Alice", 101,
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 3),
                RoomSegment.SMALL, PaymentMode.CASH, null);

        Reservation entity = mapper.toEntity(request);

        assertThat(entity.getCustomerName()).isEqualTo("Alice");
        assertThat(entity.getRoomNumber()).isEqualTo(101);
        assertThat(entity.getRoomSegment()).isEqualTo(RoomSegment.SMALL);
        assertThat(entity.getStartDate()).isEqualTo(LocalDate.of(2026, 6, 1));
        assertThat(entity.getEndDate()).isEqualTo(LocalDate.of(2026, 6, 3));
        assertThat(entity.getPaymentMode()).isEqualTo(PaymentMode.CASH);
        assertThat(entity.getReservationId()).isNull();
        assertThat(entity.getStatus()).isNull();
        assertThat(entity.getTotalAmount()).isNull();
        // amountReceived carries @Builder.Default = ZERO on the entity, so MapStruct's builder
        // leaves it at ZERO (the column is non-null) rather than null.
        assertThat(entity.getAmountReceived()).isEqualByComparingTo("0");
    }
}
