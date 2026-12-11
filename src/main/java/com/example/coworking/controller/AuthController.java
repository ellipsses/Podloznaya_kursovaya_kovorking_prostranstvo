package com.example.coworking.controller;

import com.example.coworking.dto.AuthResponse;
import com.example.coworking.dto.UserDtos;
import com.example.coworking.service.CustomUserDetailsService.AccountPrincipal;
import com.example.coworking.service.UserService;
import com.example.coworking.dto.LoginRequest;
import com.example.coworking.model.Role;
import com.example.coworking.security.JwtService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Авторизация", description = "Получение JWT по email и паролю")
public class AuthController {
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserService userService;

    @PostMapping("/register")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    @Operation(summary = "Зарегистрировать клиента")
    public UserDtos.Response register(@RequestBody @Valid UserDtos.Registration request) {
        return userService.register(request);
    }

    @PostMapping("/login")
    @Operation(summary = "Войти и получить JWT",
            description = "Вход доступен без токена. Выданный токен действует 3600 секунд.")
    public AuthResponse login(@RequestBody @Valid LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword()));

        AccountPrincipal userDetails = (AccountPrincipal) authentication.getPrincipal();

        List<String> roles = userDetails.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();

        String token = jwtService.generateToken(
                userDetails.getUsername(),
                userDetails.getAuthorities().stream()
                        .map(a -> Role.valueOf(a.getAuthority().replace("ROLE_", "")))
                        .collect(Collectors.toSet()), userDetails.id());
        return new AuthResponse(token, "Bearer", 3600, roles);
    }
}
