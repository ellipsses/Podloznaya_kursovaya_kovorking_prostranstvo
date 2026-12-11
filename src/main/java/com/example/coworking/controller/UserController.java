package com.example.coworking.controller;

import com.example.coworking.dto.UserDtos;
import com.example.coworking.model.Role;
import com.example.coworking.service.AuditService;
import com.example.coworking.service.UserService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Пользователи")
public class UserController {
    private final UserService users;
    private final AuditService audit;

    @GetMapping("/me")
    public UserDtos.Response profile(Principal principal) {
        return users.profile(principal.getName());
    }

    @PutMapping("/me")
    public UserDtos.Response updateProfile(Principal principal, @Valid @RequestBody UserDtos.Profile request) {
        return users.updateProfile(principal.getName(), request);
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public UserDtos.ResponseList findAll(@RequestParam(required = false) String q, @RequestParam(required = false) Role role,
                                        @RequestParam(required = false) Boolean blocked,
                                        @RequestParam(defaultValue = "false") boolean newestFirst) {
        return users.findAll(q, role, blocked, newestFirst);
    }

    @PostMapping("/users/save")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public UserDtos.Response create(Principal principal, @Valid @RequestBody UserDtos.Create request) {
        return users.create(principal.getName(), request);
    }

    @PutMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserDtos.Response updateAccess(Principal principal, @PathVariable Long id, @Valid @RequestBody UserDtos.Access request) {
        return users.updateAccess(principal.getName(), id, request);
    }

    @DeleteMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(Principal principal, @PathVariable Long id) {
        users.deleteById(principal.getName(), id);
    }

    @PatchMapping("/users/{id}/tariff")
    @PreAuthorize("hasRole('MANAGER')")
    public UserDtos.Response assignTariff(Principal principal, @PathVariable Long id,
                                         @Valid @RequestBody UserDtos.TariffAssignment request) {
        return users.assignTariff(principal.getName(), id, request);
    }

    @GetMapping("/audit")
    @PreAuthorize("hasRole('ADMIN')")
    public List<AuditService.Entry> audit() {
        return audit.latest();
    }
}
