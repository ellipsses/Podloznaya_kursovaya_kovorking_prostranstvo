package com.example.coworking.repository;

import com.example.coworking.model.Booking;
import com.example.coworking.model.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Set;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    List<Booking> findByUserIdOrderByStartAtDesc(Long userId);
    List<Booking> findByUserIdAndStatusIn(Long userId, Set<BookingStatus> statuses);
    List<Booking> findByStatusInAndStartAtLessThanEqual(Set<BookingStatus> statuses, Instant now);
    boolean existsByWorkspaceId(Long workspaceId);

    @Query("""
            select b from Booking b where b.workspace.id = :workspaceId and b.status in :statuses
            and b.startAt < :end and b.endAt > :start order by b.startAt
            """)
    List<Booking> occupied(Long workspaceId, Instant start, Instant end, Set<BookingStatus> statuses);

    List<Booking> findByStartAtLessThanAndEndAtGreaterThan(Instant end, Instant start);
}
