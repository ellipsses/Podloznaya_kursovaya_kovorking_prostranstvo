package com.example.coworking.controller;

import com.example.coworking.service.NotificationService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@PreAuthorize("hasRole('CLIENT')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Уведомления")
public class NotificationController {
    private final NotificationService notifications;

    @GetMapping
    public List<NotificationService.Response> unread(Principal actor) {
        return notifications.unread(actor.getName());
    }

    @PatchMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(Principal actor, @PathVariable Long id) {
        notifications.markRead(actor.getName(), id);
    }
}
