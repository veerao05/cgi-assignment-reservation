package com.cgi.reservation.mapper;

import com.cgi.reservation.dto.ReservationRequest;
import com.cgi.reservation.dto.ReservationResponse;
import com.cgi.reservation.models.Reservation;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

/**
 * MapStruct mapper between the request/response DTOs and the Reservation entity.
 */
@Mapper(componentModel = "spring")
public interface ReservationMapper {

    String RESERVATION_ID_PREFIX = "P";

    @Mapping(target = "reservationId", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "totalAmount", ignore = true)
    @Mapping(target = "amountReceived", ignore = true)
    @Mapping(target = "version", ignore = true)
    // createdAt / updatedAt are set by the @PrePersist / @PreUpdate callbacks, not from the request
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    Reservation toEntity(ReservationRequest request);

    @Mapping(target = "reservationId", source = "reservationId", qualifiedByName = "formatReservationId")
    ReservationResponse toResponse(Reservation reservation);

    @Named("formatReservationId")
    default String formatReservationId(Long reservationId) {
        return reservationId == null ? null : RESERVATION_ID_PREFIX + reservationId;
    }
}
