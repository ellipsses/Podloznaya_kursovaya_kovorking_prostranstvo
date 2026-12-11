package com.example.coworking.service.impl;

import com.example.coworking.dto.BookingDtos.*;
import com.example.coworking.exception.DomainException;
import com.example.coworking.exception.EntityNotFoundException;
import com.example.coworking.mapper.BookingMapper;
import com.example.coworking.model.*;
import com.example.coworking.repository.*;
import com.example.coworking.service.AuditService;
import com.example.coworking.service.BookingService;
import com.example.coworking.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import static com.example.coworking.model.BookingStatus.*;

@Service
@Transactional
@RequiredArgsConstructor
public class BookingServiceImpl implements BookingService {
    private final BookingRepository bookings;
    private final WorkspaceRepository workspaces;
    private final UserRepository users;
    private final HolidayRepository holidays;
    private final BookingMapper mapper;
    private final AuditService audit;
    private final Clock clock;
    private final NotificationService notifications;

    @Value("${coworking.penalty-percent:10}")
    private int penaltyPercent;

    @Override
    public Response create(String actor, Request request) {
        User user = users.findLockedByEmail(actor).orElseThrow(() -> new EntityNotFoundException("Клиент не найден"));
        return newBooking(user, user, request, NEW);
    }

    @Override
    public Response createForClient(String actor, ForClient request) {
        User client = users.findLocked(request.clientId()).orElseThrow(() -> new EntityNotFoundException("Клиент не найден"));
        return newBooking(user(actor), client, request.booking(), CONFIRMED);
    }

    private Response newBooking(User actor, User client, Request request, BookingStatus status) {
        checkClient(client);
        Booking booking = new Booking();
        booking.setUser(client);
        booking.setStatus(status);
        booking.setCreatedAt(clock.instant());
        setInterval(booking, request);
        bookings.saveAndFlush(booking);
        audit.record(actor.getId(), "BOOKING_CREATED", booking.getId());
        return mapper.toResponse(booking);
    }

    @Override
    public Response move(String actor, Long id, Update update) {
        User user = user(actor);
        Booking booking = visible(id, user, false);
        checkVersion(booking, update.version());
        if (!BookingRules.canChange(booking, clock.instant())) {
            throw DomainException.conflict("Самостоятельный перенос этой брони недоступен");
        }
        setInterval(booking, update.booking());
        return saveChange(booking, user, "BOOKING_MOVED");
    }

    @Override
    public Response change(String actor, Long id, Action action, boolean manager) {
        User user = user(actor);
        Booking booking = visible(id, user, manager);
        checkVersion(booking, action.version());
        Instant now = clock.instant();
        switch (action.command()) {
            case CONFIRM -> {
                require(manager && booking.getStatus() == NEW && now.isBefore(booking.getStartAt()));
                booking.setStatus(CONFIRMED);
            }
            case COMPLETE -> {
                require(manager && booking.getStatus() == CONFIRMED && !now.isBefore(booking.getEndAt()));
                booking.setStatus(COMPLETED);
            }
            case CANCEL -> {
                if (manager) {
                    require(booking.getStatus() == NEW || booking.getStatus() == CONFIRMED);
                    cancel(booking, reason(action.reason()), BigDecimal.ZERO);
                } else {
                    require(BookingRules.canChange(booking, now));
                    cancel(booking, "Отмена клиентом", BookingRules.penalty(booking, now, penaltyPercent));
                }
            }
            case REQUEST_CANCEL -> {
                require(!manager && (booking.getStatus() == NEW || booking.getStatus() == CONFIRMED)
                        && now.isBefore(booking.getStartAt()));
                booking.setStatusBeforeRequest(booking.getStatus());
                booking.setRequestReason(reason(action.reason()));
                booking.setRequestDecision(null);
                booking.setStatus(CANCEL_REQUESTED);
            }
            case REJECT_REQUEST, APPROVE_FREE, APPROVE_WITH_PENALTY -> {
                require(manager && booking.getStatus() == CANCEL_REQUESTED && now.isBefore(booking.getStartAt()));
                if (action.command() == Command.REJECT_REQUEST) {
                    booking.setStatus(booking.getStatusBeforeRequest());
                } else {
                    BigDecimal penalty = action.command() == Command.APPROVE_WITH_PENALTY
                            ? BookingRules.penalty(booking, now, penaltyPercent) : BigDecimal.ZERO;
                    cancel(booking, "Заявка на отмену одобрена", penalty);
                }
                booking.setRequestDecision(action.command().name());
                booking.setStatusBeforeRequest(null);
                notifications.cancellationResolved(booking);
            }
        }
        return saveChange(booking, user, "BOOKING_" + action.command());
    }

    @Scheduled(fixedDelayString = "${coworking.booking-refresh-ms:900000}")
    public void refreshStatuses() {
        Instant now = clock.instant();
        for (Booking booking : bookings.findByStatusInAndStartAtLessThanEqual(BookingStatus.OCCUPYING, now)) {
            if (booking.getStatus() == CANCEL_REQUESTED) {
                booking.setStatus(booking.getStatusBeforeRequest());
                booking.setStatusBeforeRequest(null);
                booking.setRequestDecision("EXPIRED");
                audit.record(null, "BOOKING_REQUEST_EXPIRED", booking.getId());
            }
            if (booking.getStatus() == NEW) {
                cancel(booking, "Не подтверждена вовремя", BigDecimal.ZERO);
                audit.record(null, "BOOKING_EXPIRED", booking.getId());
            } else if (booking.getStatus() == CONFIRMED && !now.isBefore(booking.getEndAt())) {
                booking.setStatus(COMPLETED);
                audit.record(null, "BOOKING_COMPLETED", booking.getId());
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Response findById(String actor, Long id, boolean manager) {
        return mapper.toResponse(visible(id, user(actor), manager));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Response> findAll(String actor, boolean manager, BookingStatus status, LocalDate from, LocalDate to,
                                  Long workspaceId, Long clientId, String sort, boolean descending) {
        if (from != null && to != null && from.isAfter(to)) {
            throw DomainException.invalid("Начальная дата позже конечной");
        }
        var order = switch (sort) {
            case "start" -> Comparator.comparing(Booking::getStartAt);
            case "created" -> Comparator.comparing(Booking::getCreatedAt);
            case "price" -> Comparator.comparing(Booking::getTotalPrice);
            default -> throw DomainException.invalid("Неизвестный критерий сортировки");
        };
        var source = manager ? bookings.findAll() : bookings.findByUserIdOrderByStartAtDesc(user(actor).getId());
        return source.stream()
                .filter(booking -> status == null || status == booking.getStatus())
                .filter(booking -> workspaceId == null || workspaceId.equals(booking.getWorkspace().getId()))
                .filter(booking -> !manager || clientId == null || clientId.equals(booking.getUser().getId()))
                .filter(booking -> from == null || booking.getEndAt().isAfter(from.atStartOfDay(clock.getZone()).toInstant()))
                .filter(booking -> to == null || booking.getStartAt().isBefore(to.plusDays(1).atStartOfDay(clock.getZone()).toInstant()))
                .sorted((descending ? order.reversed() : order).thenComparing(Booking::getId))
                .map(mapper::toResponse)
                .toList();
    }

    private void setInterval(Booking booking, Request request) {
        BookingRules.validateInterval(request.start(), request.end(), clock);
        Workspace workspace = workspaces.findLocked(request.workspaceId())
                .orElseThrow(() -> new EntityNotFoundException("Место не найдено"));
        if (!workspace.isActive() || request.guestsCount() > workspace.getCapacity()) {
            throw DomainException.invalid("Место недоступно или не подходит по вместимости");
        }
        if (holidays.existsByHolidayDate(request.start().toLocalDate())
                || request.start().toLocalTime().isBefore(workspace.getZone().getOpenTime())
                || request.end().toLocalTime().isAfter(workspace.getZone().getCloseTime())) {
            throw DomainException.invalid("Интервал вне часов работы коворкинга");
        }
        var start = request.start().atZone(clock.getZone()).toInstant();
        var end = request.end().atZone(clock.getZone()).toInstant();
        if (bookings.occupied(workspace.getId(), start, end, BookingStatus.OCCUPYING).stream()
                .anyMatch(existing -> !existing.getId().equals(booking.getId()))) {
            throw DomainException.conflict("Это время уже занято");
        }
        int discount = discount(booking.getUser());
        booking.setWorkspace(workspace);
        booking.setStartAt(start);
        booking.setEndAt(end);
        booking.setGuestsCount(request.guestsCount());
        booking.setPricePerHour(workspace.getPricePerHour());
        booking.setDiscountPercent(discount);
        booking.setTotalPrice(BookingRules.calculate(workspace.getPricePerHour(), Duration.between(start, end), discount));
    }

    private int discount(User client) {
        if (client.getTariff() == null || (client.getTariffUntil() != null
                && client.getTariffUntil().isBefore(LocalDate.now(clock)))) {
            return 0;
        }
        return client.getTariff().getDiscountPercent();
    }

    private Response saveChange(Booking booking, User actor, String action) {
        bookings.flush();
        audit.record(actor.getId(), action, booking.getId());
        return mapper.toResponse(booking);
    }

    private Booking visible(Long id, User user, boolean manager) {
        return bookings.findById(id).filter(booking -> manager || booking.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new EntityNotFoundException("Бронь не найдена"));
    }

    private User user(String email) {
        return users.findByEmail(email).orElseThrow(() -> new EntityNotFoundException("Пользователь не найден"));
    }

    private void checkClient(User client) {
        if (client.isBlocked() || !client.getRoles().contains(Role.CLIENT)) {
            throw DomainException.invalid("Бронь доступна только активному клиенту");
        }
    }

    private void checkVersion(Booking booking, Long version) {
        if (booking.getVersion() != version) {
            throw DomainException.conflict("Бронь уже изменилась. Обновите список");
        }
    }

    private void require(boolean valid) {
        if (!valid) {
            throw DomainException.conflict("Действие недоступно для текущего статуса или времени брони");
        }
    }

    private String reason(String text) {
        if (text == null || text.isBlank()) {
            throw DomainException.invalid("Укажите причину");
        }
        return text.strip();
    }

    private void cancel(Booking booking, String reason, BigDecimal penalty) {
        booking.setStatus(CANCELLED);
        booking.setReason(reason);
        booking.setPenaltyAmount(penalty);
    }
}
