package com.farmers2customers.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

/**
 * CRM quiet-hours computation for engagement sends (IST). Pure unit test —
 * no Spring context.
 */
class CustomerEngagementQuietHoursTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private static Instant ist(int hour, int minute) {
        return java.time.LocalDate.of(2026, 12, 15).atTime(hour, minute)
                .atZone(IST).toInstant();
    }

    @Test
    void disabledWindow_returnsDesired() {
        Instant desired = ist(15, 0);
        assertThat(CustomerEngagementService.nextAllowedInstant(
                desired, LocalTime.of(0, 0), LocalTime.of(0, 0))).isEqualTo(desired);
    }

    @Test
    void overnightWindow_defersLateEveningToMorning() {
        // 22:30 IST inside 21:00-08:00 → next day 08:00 IST
        Instant desired = ist(22, 30);
        Instant allowed = CustomerEngagementService.nextAllowedInstant(
                desired, LocalTime.of(21, 0), LocalTime.of(8, 0));
        assertThat(allowed.atZone(IST).toLocalTime()).isEqualTo(LocalTime.of(8, 0));
        assertThat(allowed.atZone(IST).toLocalDate())
                .isEqualTo(java.time.LocalDate.of(2026, 12, 16));
    }

    @Test
    void overnightWindow_defersEarlyMorningSameDay() {
        // 03:00 IST inside 21:00-08:00 → same day 08:00 IST
        Instant desired = ist(3, 0);
        Instant allowed = CustomerEngagementService.nextAllowedInstant(
                desired, LocalTime.of(21, 0), LocalTime.of(8, 0));
        assertThat(allowed.atZone(IST).toLocalTime()).isEqualTo(LocalTime.of(8, 0));
        assertThat(allowed.atZone(IST).toLocalDate())
                .isEqualTo(java.time.LocalDate.of(2026, 12, 15));
    }

    @Test
    void outsideWindow_returnsDesired() {
        Instant desired = ist(12, 0);
        assertThat(CustomerEngagementService.nextAllowedInstant(
                desired, LocalTime.of(21, 0), LocalTime.of(8, 0))).isEqualTo(desired);
    }

    @Test
    void daytimeWindow_defersMidday() {
        // 13:00 inside 12:00-14:00 → 14:00 same day
        Instant desired = ist(13, 0);
        Instant allowed = CustomerEngagementService.nextAllowedInstant(
                desired, LocalTime.of(12, 0), LocalTime.of(14, 0));
        assertThat(allowed.atZone(IST).toLocalTime()).isEqualTo(LocalTime.of(14, 0));
        assertThat(allowed.atZone(IST).toLocalDate())
                .isEqualTo(java.time.LocalDate.of(2026, 12, 15));
    }
}
