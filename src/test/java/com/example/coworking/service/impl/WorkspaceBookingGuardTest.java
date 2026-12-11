package com.example.coworking.service.impl;

import com.example.coworking.dto.CatalogDtos.WorkspaceRequest;
import com.example.coworking.exception.DomainException;
import com.example.coworking.model.*;
import com.example.coworking.repository.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class WorkspaceBookingGuardTest {
    @ParameterizedTest
    @ValueSource(strings = {"hidden", "capacity", "opening", "closing"})
    void refusesChangesThatInvalidateExistingBooking(String change) {
        var workspaces = mock(WorkspaceRepository.class);
        var bookings = mock(BookingRepository.class);
        var zones = mock(ZoneRepository.class);
        var clock = Clock.fixed(Instant.parse("2026-12-10T07:00:00Z"), ZoneOffset.UTC);
        var service = new WorkspaceServiceImpl(workspaces, bookings, zones, null, null, null, null, null, null, clock);
        Zone zone = new Zone();
        zone.setOpenTime(change.equals("opening") ? LocalTime.of(11, 0) : LocalTime.of(8, 0));
        zone.setCloseTime(change.equals("closing") ? LocalTime.of(10, 30) : LocalTime.of(22, 0));
        Booking booking = new Booking();
        booking.setStartAt(clock.instant().plus(Duration.ofDays(1)));
        booking.setEndAt(booking.getStartAt().plusSeconds(3600));
        booking.setGuestsCount(2);
        when(workspaces.findLocked(1L)).thenReturn(Optional.of(new Workspace()));
        when(zones.findById(1L)).thenReturn(Optional.of(zone));
        when(bookings.occupied(eq(1L), any(), any(), eq(BookingStatus.OCCUPYING))).thenReturn(List.of(booking));
        var request = new WorkspaceRequest(1L, "OS-01", "Стол", WorkspaceType.OPEN_DESK,
                change.equals("capacity") ? 1 : 2, BigDecimal.TEN, "", !change.equals("hidden"), Set.of());

        assertThatThrownBy(() -> service.update("manager@example.com", 1L, request))
                .isInstanceOf(DomainException.class).hasMessage("Изменение затрагивает действующие брони");
        verify(workspaces, never()).saveAndFlush(any());
    }
}
