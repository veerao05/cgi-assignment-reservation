package com.cgi.reservation.dto;

import com.cgi.reservation.models.enums.PaymentMode;
import com.cgi.reservation.models.enums.RoomSegment;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;

public record ReservationRequest(

        @NotBlank(message = "customerName must not be blank")
        String customerName,

        @Positive(message = "roomNumber must be positive")
        int roomNumber,

        @NotNull(message = "startDate is required")
        @FutureOrPresent(message = "startDate must not be in the past")
        LocalDate startDate,

        @NotNull(message = "endDate is required")
        LocalDate endDate,

        @NotNull(message = "roomSegment is required")
        RoomSegment roomSegment,

        @NotNull(message = "paymentMode is required")
        PaymentMode paymentMode,

        // Required only when paymentMode == CREDIT_CARD — checked in ReservationStatusResolver
        // because it has to flow through the credit-card business-exception path, not bean validation.
        String paymentReference
) {
}
