package com.example.coworking.controller;

import com.example.coworking.dto.BookingDtos.*;
import com.example.coworking.model.BookingStatus;
import com.example.coworking.service.BookingService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Бронирование")
public class BookingController {
    private final BookingService bookings;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CLIENT')")
    public Response create(Principal actor, @RequestBody @Valid Request request) {
        return bookings.create(actor.getName(), request);
    }

    @PostMapping("/for-client")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MANAGER')")
    public Response createForClient(Principal actor, @RequestBody @Valid ForClient request) {
        return bookings.createForClient(actor.getName(), request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('CLIENT')")
    public Response update(Principal actor, @PathVariable Long id, @RequestBody @Valid Update request) {
        return bookings.move(actor.getName(), id, request);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('CLIENT', 'MANAGER')")
    public Response change(Principal actor, @PathVariable Long id, @RequestBody @Valid Action request,
                           jakarta.servlet.http.HttpServletRequest http) {
        return bookings.change(actor.getName(), id, request, http.isUserInRole("MANAGER"));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CLIENT', 'MANAGER')")
    public Response details(Principal actor, @PathVariable Long id, jakarta.servlet.http.HttpServletRequest http) {
        return bookings.findById(actor.getName(), id, http.isUserInRole("MANAGER"));
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('CLIENT')")
    public List<Response> my(Principal actor, @RequestParam(required = false) BookingStatus status,
                             @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
                             @RequestParam(required = false) Long workspaceId, @RequestParam(defaultValue = "start") String sort,
                             @RequestParam(defaultValue = "true") boolean descending) {
        return bookings.findAll(actor.getName(), false, status, from, to, workspaceId, null, sort, descending);
    }

    @GetMapping
    @PreAuthorize("hasRole('MANAGER')")
    public List<Response> all(Principal actor, @RequestParam(required = false) BookingStatus status,
                              @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
                              @RequestParam(required = false) Long workspaceId, @RequestParam(required = false) Long clientId,
                              @RequestParam(defaultValue = "start") String sort,
                              @RequestParam(defaultValue = "true") boolean descending) {
        return bookings.findAll(actor.getName(), true, status, from, to, workspaceId, clientId, sort, descending);
    }
}
