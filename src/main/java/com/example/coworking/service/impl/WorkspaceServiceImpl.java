package com.example.coworking.service.impl;

import com.example.coworking.dto.BookingDtos.Interval;
import com.example.coworking.dto.CatalogDtos.*;
import com.example.coworking.exception.DomainException;
import com.example.coworking.exception.EntityNotFoundException;
import com.example.coworking.mapper.WorkspaceMapper;
import com.example.coworking.model.*;
import com.example.coworking.repository.*;
import com.example.coworking.service.AuditService;
import com.example.coworking.service.WorkspaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class WorkspaceServiceImpl implements WorkspaceService {
    private final WorkspaceRepository workspaces;
    private final BookingRepository bookings;
    private final ZoneRepository zones;
    private final AmenityRepository amenities;
    private final TariffRepository tariffs;
    private final HolidayRepository holidays;
    private final UserRepository users;
    private final WorkspaceMapper mapper;
    private final AuditService audit;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public WorkspaceList findAll(Filter filter, int page, int size, String sort, boolean descending, boolean staff) {
        if (page < 0 || size < 1 || size > 100) {
            throw DomainException.invalid("Номер страницы должен быть неотрицательным, размер — от 1 до 100");
        }
        if (filter.freeFrom() != null || filter.freeTo() != null) {
            BookingRules.validateInterval(filter.freeFrom(), filter.freeTo(), clock);
            if (holidays.existsByHolidayDate(filter.freeFrom().toLocalDate())) {
                return new WorkspaceList(List.of(), 0, 0);
            }
        }
        String orderBy = switch (sort) {
            case "name", "pricePerHour", "capacity", "code" -> sort;
            case "zone" -> "zone.name";
            default -> throw DomainException.invalid("Неизвестный критерий сортировки");
        };
        Sort order = Sort.by(descending ? Sort.Direction.DESC : Sort.Direction.ASC, orderBy).and(Sort.by("id"));
        var result = workspaces.findAll(WorkspaceSpecifications.matching(filter, staff, clock.getZone()),
                PageRequest.of(page, size, order));
        return new WorkspaceList(result.map(mapper::toSummary).getContent(), result.getTotalElements(), result.getTotalPages());
    }

    @Override
    @Transactional(readOnly = true)
    public WorkspaceDetails findById(Long id, boolean staff) {
        return mapper.toDetails(visibleWorkspace(id, staff));
    }

    @Override
    public WorkspaceSummary save(String actor, WorkspaceRequest request) {
        Workspace workspace = new Workspace();
        apply(workspace, request, zone(request.zoneId()));
        workspaces.saveAndFlush(workspace);
        audit.record(actorId(actor), "WORKSPACE_CREATED", workspace.getId());
        return mapper.toSummary(workspace);
    }

    @Override
    public WorkspaceSummary update(String actor, Long id, WorkspaceRequest request) {
        Workspace workspace = locked(id);
        Zone zone = zone(request.zoneId());
        var now = clock.instant();
        var future = bookings.occupied(id, now, java.time.Instant.parse("9999-12-31T23:59:59Z"), BookingStatus.OCCUPYING);
        if (future.stream().anyMatch(booking -> !request.active() || request.capacity() < booking.getGuestsCount()
                || booking.getStartAt().atZone(clock.getZone()).toLocalTime().isBefore(zone.getOpenTime())
                || booking.getEndAt().atZone(clock.getZone()).toLocalTime().isAfter(zone.getCloseTime()))) {
            throw DomainException.conflict("Изменение затрагивает действующие брони");
        }
        apply(workspace, request, zone);
        audit.record(actorId(actor), "WORKSPACE_UPDATED", id);
        return mapper.toSummary(workspace);
    }

    @Override
    public void deleteById(String actor, Long id) {
        Workspace workspace = locked(id);
        if (bookings.existsByWorkspaceId(id)) {
            throw DomainException.conflict("У места есть брони. Удаление недоступно");
        }
        workspaces.delete(workspace);
        audit.record(actorId(actor), "WORKSPACE_DELETED", id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Interval> availability(Long id, LocalDate date, boolean staff) {
        visibleWorkspace(id, staff);
        var zone = clock.getZone();
        var start = date.atStartOfDay(zone).toInstant();
        var end = date.plus(1, ChronoUnit.DAYS).atStartOfDay(zone).toInstant();
        return bookings.occupied(id, start, end, BookingStatus.OCCUPYING).stream()
                .map(booking -> new Interval(LocalDateTime.ofInstant(booking.getStartAt(), zone),
                        LocalDateTime.ofInstant(booking.getEndAt(), zone)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Reference reference() {
        Sort order = Sort.by("name");
        return new Reference(zones.findAll(order).stream().map(mapper::toZone).toList(),
                amenities.findAll(order).stream().map(mapper::toAmenity).toList(),
                tariffs.findAll(order).stream().map(mapper::toTariff).toList(),
                holidays.findAll(Sort.by("holidayDate")).stream().map(mapper::toHoliday).toList(), clock.getZone().getId());
    }

    private void apply(Workspace workspace, WorkspaceRequest request, Zone zone) {
        var ids = request.amenityIds() == null ? java.util.Set.<Long>of() : request.amenityIds();
        var equipment = amenities.findAllById(ids);
        if (equipment.size() != ids.size()) {
            throw DomainException.invalid("Часть оборудования не найдена");
        }
        workspace.setZone(zone);
        workspace.setCode(request.code().strip());
        workspace.setName(request.name().strip());
        workspace.setType(request.type());
        workspace.setCapacity(request.capacity());
        workspace.setPricePerHour(request.pricePerHour());
        workspace.setDescription(request.description());
        workspace.setActive(request.active());
        workspace.setAmenities(new HashSet<>(equipment));
    }

    private Zone zone(Long id) {
        return zones.findById(id).orElseThrow(() -> new EntityNotFoundException("Зона не найдена"));
    }

    private Workspace visibleWorkspace(Long id, boolean staff) {
        return workspaces.findById(id).filter(workspace -> staff || workspace.isActive())
                .orElseThrow(() -> new EntityNotFoundException("Место не найдено"));
    }

    private Workspace locked(Long id) {
        return workspaces.findLocked(id).orElseThrow(() -> new EntityNotFoundException("Место не найдено"));
    }

    private Long actorId(String actor) {
        return users.findByEmail(actor).orElseThrow(() -> new EntityNotFoundException("Пользователь не найден")).getId();
    }
}
