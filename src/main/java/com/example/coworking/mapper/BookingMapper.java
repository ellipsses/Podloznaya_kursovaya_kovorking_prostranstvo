package com.example.coworking.mapper;

import com.example.coworking.dto.BookingDtos.Response;
import com.example.coworking.model.Booking;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class BookingMapper {
    private final Clock clock;

    public Response toResponse(Booking booking) {
        var zone = clock.getZone();
        return new Response(booking.getId(), booking.getWorkspace().getId(), booking.getWorkspace().getName(),
                booking.getUser().getFullName(), LocalDateTime.ofInstant(booking.getStartAt(), zone),
                LocalDateTime.ofInstant(booking.getEndAt(), zone), booking.getGuestsCount(), booking.getStatus(),
                booking.getPricePerHour(), booking.getDiscountPercent(), booking.getTotalPrice(), booking.getPenaltyAmount(),
                booking.getReason(), booking.getRequestReason(), booking.getRequestDecision(),
                LocalDateTime.ofInstant(booking.getCreatedAt(), zone), booking.getVersion());
    }
}
