package com.example.coworking.dto;

import com.example.coworking.model.WorkspaceType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

public final class CatalogDtos {
    private CatalogDtos() {}

    public record ZoneInfo(Long id, String name, int floor, String description, LocalTime openTime, LocalTime closeTime) {}
    public record AmenityInfo(Long id, String name, String description) {}
    public record TariffInfo(Long id, String name, int discountPercent, String description) {}
    public record HolidayInfo(Long id, LocalDate date, String name) {}
    public record Reference(List<ZoneInfo> zones, List<AmenityInfo> amenities, List<TariffInfo> tariffs,
                            List<HolidayInfo> holidays, String timeZone) {}

    public record WorkspaceRequest(@NotNull @Positive Long zoneId,
                                   @NotBlank @Size(max = 30) String code,
                                   @NotBlank @Size(max = 120) String name,
                                   @NotNull WorkspaceType type, @Min(1) @Max(32767) int capacity,
                                   @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal pricePerHour,
                                   @Size(max = 500) String description, @NotNull Boolean active,
                                   Set<@Positive Long> amenityIds) {}

    public record WorkspaceSummary(Long id, String code, String name, String zone, WorkspaceType type,
                                   int capacity, BigDecimal pricePerHour, boolean active) {}
    public record WorkspaceDetails(Long id, String code, String name, ZoneInfo zone, WorkspaceType type,
                                   int capacity, BigDecimal pricePerHour, String description, boolean active,
                                   List<AmenityInfo> amenities) {}
    public record WorkspaceList(List<WorkspaceSummary> workspaces, long count, int pages) {}
    public record Filter(@Size(max = 120) String q, @Positive Long zoneId, WorkspaceType type,
                         @Min(1) Integer capacity, @DecimalMin("0") BigDecimal maxPrice,
                         Set<@Positive Long> amenityIds, LocalDateTime freeFrom, LocalDateTime freeTo) {}
}
