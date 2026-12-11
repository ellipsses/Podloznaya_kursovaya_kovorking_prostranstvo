package com.example.coworking.service.impl;

import com.example.coworking.exception.DomainException;
import com.example.coworking.model.Booking;
import com.example.coworking.model.BookingStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.*;

import static org.assertj.core.api.Assertions.*;

class BookingRulesTest {
    private static final Instant NOW = Instant.parse("2026-12-08T07:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("Europe/Moscow"));

    @Test
    void priceUsesHalfHoursAndRoundsToKopecks() {
        assertThat(BookingRules.calculate(new BigDecimal("199.99"), Duration.ofMinutes(90), 0)).isEqualByComparingTo("299.99");
        assertThat(BookingRules.calculate(new BigDecimal("199.99"), Duration.ofMinutes(90), 50)).isEqualByComparingTo("149.99");
    }

    @Test
    void validatesIntervalBoundaries() {
        LocalDateTime start = LocalDateTime.now(CLOCK);
        BookingRules.validateInterval(start.plusDays(60), start.plusDays(60).plusHours(1), CLOCK);
        assertThatThrownBy(() -> BookingRules.validateInterval(start, start.plusHours(12).plusMinutes(30), CLOCK))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> BookingRules.validateInterval(start.plusDays(61), start.plusDays(61).plusHours(1), CLOCK))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> BookingRules.validateInterval(start, start.plusDays(1), CLOCK)).isInstanceOf(DomainException.class);
    }

    @Test
    void freeChangeAndPenaltyRespectCutoffs() {
        Booking booking = new Booking();
        booking.setStatus(BookingStatus.NEW);
        booking.setStartAt(NOW.plus(Duration.ofHours(24)));
        booking.setCreatedAt(NOW.minus(Duration.ofHours(1)));
        booking.setTotalPrice(new BigDecimal("550.01"));
        assertThat(BookingRules.canChange(booking, NOW)).isTrue();
        assertThat(BookingRules.penalty(booking, NOW, 10)).isEqualByComparingTo("0");
        assertThat(BookingRules.canChange(booking, NOW.plusSeconds(1))).isFalse();
        assertThat(BookingRules.penalty(booking, NOW.plusSeconds(1), 10)).isEqualByComparingTo("55.00");
        booking.setCreatedAt(NOW.minusSeconds(900));
        assertThat(BookingRules.canChange(booking, NOW)).isTrue();
        booking.setStartAt(NOW);
        assertThat(BookingRules.canChange(booking, NOW)).isFalse();
    }

    @Test
    void rejectsMissingTimesOffGridAndReversedIntervals() {
        LocalDateTime start = LocalDateTime.now(CLOCK).plusDays(1);
        LocalDateTime[][] invalid = {
            {null, start}, {start, null},
            {start.plusSeconds(1), start.plusHours(1)},
            {start.plusNanos(1), start.plusHours(1)},
            {start, start.plusHours(1).plusMinutes(1)},
            {start, start.plusHours(1).plusSeconds(1)},
            {start, start.plusHours(1).plusNanos(1)},
            {start, start.minusHours(1)}, {start, start}
        };
        for (LocalDateTime[] pair : invalid) {
            assertThatThrownBy(() -> BookingRules.validateInterval(pair[0], pair[1], CLOCK))
                    .isInstanceOf(DomainException.class);
        }
        BookingRules.validateInterval(start, start.plusHours(12), CLOCK);
    }

    @Test
    void confirmedBookingCannotBeChangedEvenInsideGracePeriod() {
        Booking booking = new Booking();
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setStartAt(NOW.plusSeconds(3600));
        booking.setCreatedAt(NOW);
        assertThat(BookingRules.canChange(booking, NOW)).isFalse();
    }
}
