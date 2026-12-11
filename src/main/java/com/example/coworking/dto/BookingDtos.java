package com.example.coworking.dto;

import com.example.coworking.model.BookingStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class BookingDtos {
    private BookingDtos() {}

    public record Request(@NotNull @Positive Long workspaceId, @NotNull LocalDateTime start,
                          @NotNull LocalDateTime end, @Min(1) int guestsCount) {}
    public record ForClient(@NotNull @Positive Long clientId, @Valid @NotNull Request booking) {}
    public record Update(@NotNull @PositiveOrZero Long version, @Valid @NotNull Request booking) {}
    public record Action(@NotNull @PositiveOrZero Long version, @NotNull Command command, @Size(max = 255) String reason) {}
    public enum Command {
        CONFIRM, COMPLETE, CANCEL, REQUEST_CANCEL, REJECT_REQUEST, APPROVE_FREE, APPROVE_WITH_PENALTY
    }
    public record Response(Long id, Long workspaceId, String workspace, String client,
                           LocalDateTime start, LocalDateTime end, int guestsCount, BookingStatus status,
                           BigDecimal pricePerHour, int discountPercent, BigDecimal totalPrice, BigDecimal penaltyAmount,
                           String reason, String requestReason, String requestDecision, LocalDateTime createdAt, long version) {}
    public record Interval(LocalDateTime start, LocalDateTime end) {}
}
