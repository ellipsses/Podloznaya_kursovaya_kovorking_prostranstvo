package com.example.coworking.repository;

import com.example.coworking.dto.CatalogDtos.Filter;
import com.example.coworking.model.Booking;
import com.example.coworking.model.BookingStatus;
import com.example.coworking.model.Workspace;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Locale;

public final class WorkspaceSpecifications {
    private WorkspaceSpecifications() {}

    public static Specification<Workspace> matching(Filter filter, boolean includeInactive, ZoneId zone) {
        return (workspace, query, cb) -> {
            var conditions = new ArrayList<Predicate>();
            if (!includeInactive || filter.freeFrom() != null) {
                conditions.add(cb.isTrue(workspace.get("active")));
            }
            if (filter.q() != null && !filter.q().isBlank()) {
                String term = "%" + filter.q().strip().toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                conditions.add(cb.or(cb.like(cb.lower(workspace.get("name")), term, '\\'),
                        cb.like(cb.lower(workspace.get("code")), term, '\\'),
                        cb.like(cb.lower(workspace.get("description")), term, '\\')));
            }
            if (filter.zoneId() != null) {
                conditions.add(cb.equal(workspace.get("zone").get("id"), filter.zoneId()));
            }
            if (filter.type() != null) {
                conditions.add(cb.equal(workspace.get("type"), filter.type()));
            }
            if (filter.capacity() != null) {
                conditions.add(cb.ge(workspace.get("capacity"), filter.capacity()));
            }
            if (filter.maxPrice() != null) {
                conditions.add(cb.le(workspace.get("pricePerHour"), filter.maxPrice()));
            }
            if (filter.amenityIds() != null) {
                for (Long amenityId : filter.amenityIds()) {
                    var hasAmenity = query.subquery(Long.class);
                    var item = hasAmenity.correlate(workspace).join("amenities");
                    hasAmenity.select(item.get("id")).where(cb.equal(item.get("id"), amenityId));
                    conditions.add(cb.exists(hasAmenity));
                }
            }
            if (filter.freeFrom() != null) {
                var occupied = query.subquery(Long.class);
                var booking = occupied.from(Booking.class);
                occupied.select(booking.get("id")).where(cb.equal(booking.get("workspace"), workspace),
                        booking.get("status").in(BookingStatus.OCCUPYING),
                        cb.lessThan(booking.get("startAt"), filter.freeTo().atZone(zone).toInstant()),
                        cb.greaterThan(booking.get("endAt"), filter.freeFrom().atZone(zone).toInstant()));
                conditions.add(cb.not(cb.exists(occupied)));
                conditions.add(cb.lessThanOrEqualTo(workspace.get("zone").get("openTime"), filter.freeFrom().toLocalTime()));
                conditions.add(cb.greaterThanOrEqualTo(workspace.get("zone").get("closeTime"), filter.freeTo().toLocalTime()));
            }
            return cb.and(conditions);
        };
    }
}
