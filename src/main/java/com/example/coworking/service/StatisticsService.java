package com.example.coworking.service;

import com.example.coworking.exception.DomainException;
import com.example.coworking.model.Booking;
import com.example.coworking.model.BookingStatus;
import com.example.coworking.model.Role;
import com.example.coworking.repository.BookingRepository;
import com.example.coworking.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.groupingBy;

@Service
@RequiredArgsConstructor
public class StatisticsService {
    private final BookingRepository bookings;
    private final UserRepository users;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Report report(LocalDate from, LocalDate to, boolean admin) {
        LocalDate finish = to == null ? LocalDate.now(clock).plusDays(30) : to;
        LocalDate start = from == null ? finish.minusDays(60) : from;
        if (start.isAfter(finish) || start.plusYears(1).isBefore(finish)) {
            throw DomainException.invalid("Укажите период до одного года");
        }
        List<Booking> selected = bookings.findByStartAtLessThanAndEndAtGreaterThan(
                finish.plusDays(1).atStartOfDay(clock.getZone()).toInstant(),
                start.atStartOfDay(clock.getZone()).toInstant());
        Map<BookingStatus, Long> counts = new EnumMap<>(BookingStatus.class);
        for (BookingStatus status : BookingStatus.values()) {
            counts.put(status, 0L);
        }
        selected.forEach(booking -> counts.merge(booking.getStatus(), 1L, Long::sum));
        double average = selected.stream().filter(booking -> booking.getStatus() == BookingStatus.CONFIRMED
                        || booking.getStatus() == BookingStatus.COMPLETED)
                .mapToLong(booking -> Duration.between(booking.getStartAt(), booking.getEndAt()).toMinutes())
                .average().orElse(0);
        BigDecimal penalties = selected.stream().map(Booking::getPenaltyAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        var roles = admin ? users.findAll().stream().flatMap(user -> user.getRoles().stream())
                .collect(groupingBy(role -> role, counting())) : Map.<Role, Long>of();
        return new Report(start, finish, counts, Math.round(average), penalties, admin ? users.count() : null, roles);
    }

    public record Report(LocalDate from, LocalDate to, Map<BookingStatus, Long> bookingsByStatus,
                         long averageMinutes, BigDecimal penalties, Long totalUsers, Map<Role, Long> usersByRole) {}
}
