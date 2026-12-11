package com.example.coworking.service.impl;

import com.example.coworking.exception.DomainException;
import com.example.coworking.model.Booking;
import com.example.coworking.model.BookingStatus;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;

final class BookingRules {
    private BookingRules() {}

    static void validateInterval(LocalDateTime start, LocalDateTime end, Clock clock) {
        if (start == null || end == null || !start.toLocalDate().equals(end.toLocalDate())
                || !onGrid(start) || !onGrid(end)) {
            throw DomainException.invalid("Укажите начало и конец в пределах одного дня с шагом 30 минут");
        }
        long minutes = Duration.between(start, end).toMinutes();
        if (minutes < 60 || minutes > 720) {
            throw DomainException.invalid("Бронь должна длиться от 1 до 12 часов");
        }
        if (start.isBefore(LocalDateTime.now(clock)) || start.isAfter(LocalDateTime.now(clock).plusDays(60))) {
            throw DomainException.invalid("Начало должно быть в ближайшие 60 дней");
        }
    }

    private static boolean onGrid(LocalDateTime time) {
        return time.getMinute() % 30 == 0 && time.getSecond() == 0 && time.getNano() == 0;
    }

    static BigDecimal calculate(BigDecimal price, Duration duration, int discount) {
        return price.multiply(BigDecimal.valueOf(duration.toMinutes()))
                .multiply(BigDecimal.valueOf(100 - discount)).divide(BigDecimal.valueOf(6000), 2, RoundingMode.HALF_UP);
    }

    static boolean canChange(Booking booking, Instant now) {
        return booking.getStatus() == BookingStatus.NEW && now.isBefore(booking.getStartAt())
                && (!now.plus(Duration.ofHours(24)).isAfter(booking.getStartAt())
                || !now.isAfter(booking.getCreatedAt().plus(Duration.ofMinutes(15))));
    }

    static BigDecimal penalty(Booking booking, Instant now, int percent) {
        if (!now.plus(Duration.ofHours(24)).isAfter(booking.getStartAt())) {
            return BigDecimal.ZERO.setScale(2);
        }
        return booking.getTotalPrice().multiply(BigDecimal.valueOf(percent, 2)).setScale(2, RoundingMode.HALF_UP);
    }
}
