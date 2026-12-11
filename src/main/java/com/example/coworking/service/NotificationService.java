package com.example.coworking.service;

import com.example.coworking.exception.EntityNotFoundException;
import com.example.coworking.model.Booking;
import com.example.coworking.model.Notification;
import com.example.coworking.repository.NotificationRepository;
import com.example.coworking.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class NotificationService {
    private final NotificationRepository notifications;
    private final UserRepository users;
    private final Clock clock;

    public void cancellationResolved(Booking booking) {
        Notification notification = new Notification();
        notification.setUserId(booking.getUser().getId());
        notification.setBookingId(booking.getId());
        notification.setWorkspaceName(booking.getWorkspace().getName());
        notification.setDecision(booking.getRequestDecision());
        notification.setPenaltyAmount(booking.getPenaltyAmount());
        notification.setCreatedAt(clock.instant());
        notifications.save(notification);
    }

    @Transactional(readOnly = true)
    public List<Response> unread(String email) {
        return notifications.findByUserIdAndReadFalseOrderByIdDesc(userId(email)).stream()
                .map(item -> new Response(item.getId(), item.getBookingId(), item.getWorkspaceName(),
                        item.getDecision(), item.getPenaltyAmount(), item.getCreatedAt()))
                .toList();
    }

    public void markRead(String email, Long id) {
        if (notifications.markRead(id, userId(email)) == 0) {
            throw new EntityNotFoundException("Уведомление не найдено");
        }
    }

    private Long userId(String email) {
        return users.findByEmail(email).orElseThrow(() -> new EntityNotFoundException("Пользователь не найден")).getId();
    }

    public record Response(Long id, Long bookingId, String workspace, String decision,
                           BigDecimal penaltyAmount, Instant createdAt) {}
}
