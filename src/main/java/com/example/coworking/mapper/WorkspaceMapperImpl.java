package com.example.coworking.mapper;

import com.example.coworking.dto.CatalogDtos.*;
import com.example.coworking.model.*;
import org.springframework.stereotype.Component;

import java.util.Comparator;

@Component
public class WorkspaceMapperImpl implements WorkspaceMapper {
    @Override
    public WorkspaceSummary toSummary(Workspace workspace) {
        return new WorkspaceSummary(workspace.getId(), workspace.getCode(), workspace.getName(), workspace.getZone().getName(),
                workspace.getType(), workspace.getCapacity(), workspace.getPricePerHour(), workspace.isActive());
    }

    @Override
    public WorkspaceDetails toDetails(Workspace workspace) {
        return new WorkspaceDetails(workspace.getId(), workspace.getCode(), workspace.getName(), toZone(workspace.getZone()),
                workspace.getType(), workspace.getCapacity(), workspace.getPricePerHour(), workspace.getDescription(),
                workspace.isActive(), workspace.getAmenities().stream().sorted(Comparator.comparing(Amenity::getName))
                .map(this::toAmenity).toList());
    }

    @Override
    public ZoneInfo toZone(Zone zone) {
        return new ZoneInfo(zone.getId(), zone.getName(), zone.getFloor(), zone.getDescription(), zone.getOpenTime(), zone.getCloseTime());
    }

    @Override
    public AmenityInfo toAmenity(Amenity amenity) {
        return new AmenityInfo(amenity.getId(), amenity.getName(), amenity.getDescription());
    }

    @Override
    public TariffInfo toTariff(Tariff tariff) {
        return new TariffInfo(tariff.getId(), tariff.getName(), tariff.getDiscountPercent(), tariff.getDescription());
    }

    @Override
    public HolidayInfo toHoliday(Holiday holiday) {
        return new HolidayInfo(holiday.getId(), holiday.getHolidayDate(), holiday.getName());
    }
}
