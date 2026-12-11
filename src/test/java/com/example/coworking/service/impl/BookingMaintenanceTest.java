package com.example.coworking.service.impl;

import com.example.coworking.mapper.BookingMapper;
import com.example.coworking.model.Booking;
import com.example.coworking.model.BookingStatus;
import com.example.coworking.repository.BookingRepository;
import com.example.coworking.service.AuditService;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class BookingMaintenanceTest {
    @Test
    void unresolvedCancellationReturnsToConfirmedAtStart() {
        Instant now = Instant.parse("2026-12-08T07:00:00Z");
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        BookingRepository repository = mock(BookingRepository.class);
        AuditService audit = mock(AuditService.class);
        BookingServiceImpl service = new BookingServiceImpl(repository, null, null, null, new BookingMapper(clock), audit, clock, mock(com.example.coworking.service.NotificationService.class));
        Booking booking = new Booking();
        booking.setId(42L);
        booking.setStatus(BookingStatus.CANCEL_REQUESTED);
        booking.setStatusBeforeRequest(BookingStatus.CONFIRMED);
        booking.setEndAt(now.plusSeconds(60));
        when(repository.findByStatusInAndStartAtLessThanEqual(BookingStatus.OCCUPYING, now)).thenReturn(List.of(booking));

        service.refreshStatuses();

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.getStatusBeforeRequest()).isNull();
        assertThat(booking.getRequestDecision()).isEqualTo("EXPIRED");
        verify(audit).record(null, "BOOKING_REQUEST_EXPIRED", 42L);
    }
}
