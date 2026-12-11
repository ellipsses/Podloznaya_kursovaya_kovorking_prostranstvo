package com.example.coworking.dto;

import com.example.coworking.model.Role;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;

public final class UserDtos {
    private UserDtos() {}

    public record Registration(@NotBlank @Email @Size(max = 254) String email,
                               @NotBlank @Size(min = 8, max = 72) String password,
                               @NotBlank @Size(max = 150) String fullName,
                               @Pattern(regexp = "\\+?[0-9]{7,15}") String phone) {}

    public record Create(@NotNull @jakarta.validation.Valid Registration account,
                         @NotNull Role role) {}

    public record Access(@NotNull Role role, boolean blocked) {}

    public record Profile(@NotBlank @Size(max = 150) String fullName,
                          @Pattern(regexp = "\\+?[0-9]{7,15}") String phone,
                          @Size(min = 8, max = 72) String password) {}

    public record TariffAssignment(@NotNull @Positive Long tariffId, LocalDate until) {}

    public record Response(Long id, String email, String fullName, String phone, Set<Role> roles,
                           boolean blocked, Instant createdAt, Long tariffId, LocalDate tariffUntil) {}

    public record ResponseList(java.util.List<Response> users, int count) {}
}
