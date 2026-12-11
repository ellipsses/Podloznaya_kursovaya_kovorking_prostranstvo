package com.example.coworking.configuration;

import com.example.coworking.dto.UserDtos.Registration;
import com.example.coworking.mapper.UserMapper;
import com.example.coworking.model.Role;
import com.example.coworking.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class AppInitializer implements ApplicationRunner {
    private final UserRepository users;
    private final UserMapper mapper;
    private final PasswordEncoder passwords;
    private final Clock clock;

    @Value("${coworking.demo:false}")
    private boolean demo;
    @Value("${coworking.admin-password:}")
    private String adminPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        users.lockAdministration();
        if (demo) {
            createIfMissing("admin@example.com", "admin-demo-21", "Администратор", Role.ADMIN);
            createIfMissing("manager@example.com", "manager-demo-21", "Менеджер", Role.MANAGER);
            createIfMissing("client@example.com", "client-demo-21", "Демо-клиент", Role.CLIENT);
        } else if (!adminPassword.isBlank()) {
            if (adminPassword.length() < 8 || adminPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
                throw new IllegalArgumentException("Пароль администратора должен содержать от 8 символов и занимать не более 72 байт");
            }
            createIfMissing("admin@example.com", adminPassword, "Администратор", Role.ADMIN);
        }
    }

    private void createIfMissing(String email, String password, String name, Role role) {
        if (users.existsByEmail(email)) {
            return;
        }
        var user = mapper.toEntity(new Registration(email, password, name, null));
        user.setEmail(email);
        user.setPassword(passwords.encode(password));
        user.setRoles(Set.of(role));
        user.setCreatedAt(clock.instant());
        users.save(user);
    }
}
