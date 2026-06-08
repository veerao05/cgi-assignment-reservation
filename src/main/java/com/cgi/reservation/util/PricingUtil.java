package com.cgi.reservation.util;

import com.cgi.reservation.models.enums.RoomSegment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Stateless pricing rules. Pure functions — easy to unit-test in isolation.
 * Placeholder nightly rates by segment; replace with config-driven rates if/when needed.
 */
public final class PricingUtil {

    private PricingUtil() {
        // utility class — not instantiable
    }

    /**
     * Total price = nightly rate of the segment × number of nights between start and end.
     */
    public static BigDecimal totalAmount(LocalDate startDate, LocalDate endDate, RoomSegment segment) {
        long nights = ChronoUnit.DAYS.between(startDate, endDate);
        BigDecimal rate = nightlyRate(segment);
        return rate.multiply(BigDecimal.valueOf(nights));
    }

    public static BigDecimal nightlyRate(RoomSegment segment) {
        return switch (segment) {
            case SMALL -> new BigDecimal("100");
            case MEDIUM -> new BigDecimal("150");
            case LARGE -> new BigDecimal("200");
            case EXTRA_LARGE -> new BigDecimal("300");
        };
    }
}
