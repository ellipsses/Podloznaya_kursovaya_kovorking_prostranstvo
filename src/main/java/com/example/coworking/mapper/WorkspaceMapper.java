package com.example.coworking.mapper;

import com.example.coworking.dto.CatalogDtos.*;
import com.example.coworking.model.Workspace;
import com.example.coworking.model.Zone;
import com.example.coworking.model.Amenity;
import com.example.coworking.model.Tariff;
import com.example.coworking.model.Holiday;

public interface WorkspaceMapper {
    WorkspaceSummary toSummary(Workspace workspace);
    WorkspaceDetails toDetails(Workspace workspace);
    ZoneInfo toZone(Zone zone);
    AmenityInfo toAmenity(Amenity amenity);
    TariffInfo toTariff(Tariff tariff);
    HolidayInfo toHoliday(Holiday holiday);
}
