package com.cgi.reservation.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.cgi.reservation.models.enums.RoomSegment;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PricingUtilTest {

    private static final LocalDate START = LocalDate.of(2026, 6, 1);

    @Test
    void nightlyRateReturnsExpectedRatePerSegment() {
        assertThat(PricingUtil.nightlyRate(RoomSegment.SMALL)).isEqualByComparingTo("100");
        assertThat(PricingUtil.nightlyRate(RoomSegment.MEDIUM)).isEqualByComparingTo("150");
        assertThat(PricingUtil.nightlyRate(RoomSegment.LARGE)).isEqualByComparingTo("200");
        assertThat(PricingUtil.nightlyRate(RoomSegment.EXTRA_LARGE)).isEqualByComparingTo("300");
    }

    @Test
    void totalAmountOneNightSmall() {
        BigDecimal total = PricingUtil.totalAmount(START, START.plusDays(1), RoomSegment.SMALL);
        assertThat(total).isEqualByComparingTo("100");
    }

    @Test
    void totalAmountSevenNightsLarge() {
        BigDecimal total = PricingUtil.totalAmount(START, START.plusDays(7), RoomSegment.LARGE);
        assertThat(total).isEqualByComparingTo("1400");
    }

    @Test
    void totalAmountThirtyNightsExtraLarge() {
        BigDecimal total = PricingUtil.totalAmount(START, START.plusDays(30), RoomSegment.EXTRA_LARGE);
        assertThat(total).isEqualByComparingTo("9000");
    }
}
