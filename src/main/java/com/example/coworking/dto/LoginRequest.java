package com.example.coworking.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class LoginRequest {
    @JsonProperty("email")
    @Email (message = "Некорректный email")
    @NotBlank (message = "Email обязателен")
    @Schema(description = "Email пользователя", example = "admin@example.com")
    private String email;
    @JsonProperty("password")
    @NotBlank (message = "Пароль обязателен")
    @Schema(description = "Пароль пользователя", example = "admin",
            format = "password", accessMode = Schema.AccessMode.WRITE_ONLY)
    private String password;
}
