package com.example.coworking.service.impl;

import com.example.coworking.dto.UserDtos;
import com.example.coworking.exception.DomainException;
import com.example.coworking.exception.EmailAlreadyExistsException;
import com.example.coworking.exception.EntityNotFoundException;
import com.example.coworking.mapper.UserMapper;
import com.example.coworking.model.*;
import com.example.coworking.repository.BookingRepository;
import com.example.coworking.repository.TariffRepository;
import com.example.coworking.repository.UserRepository;
import com.example.coworking.service.AuditService;
import com.example.coworking.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;

@Service
@Transactional
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {
    private final UserRepository userRepository;
    private final BookingRepository bookingRepository;
    private final TariffRepository tariffRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;
    private final Clock clock;

    @Override
    public UserDtos.Response register(UserDtos.Registration request) {
        return createAccount(request, Role.CLIENT);
    }

    @Override
    public UserDtos.Response create(String actor, UserDtos.Create request) {
        UserDtos.Response result = createAccount(request.account(), request.role());
        audit.record(findByEmail(actor).getId(), "USER_CREATED", result.id());
        return result;
    }

    private UserDtos.Response createAccount(UserDtos.Registration request, Role role) {
        String email = request.email().strip().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyExistsException("Этот email уже используется");
        }
        User user = userMapper.toEntity(request);
        user.setEmail(email);
        user.setPassword(encode(request.password()));
        user.setCreatedAt(clock.instant());
        user.setRoles(Set.of(role));
        return userMapper.toResponse(userRepository.saveAndFlush(user));
    }

    @Transactional(readOnly = true)
    @Override
    public UserDtos.Response profile(String email) {
        return userMapper.toResponse(findByEmail(email));
    }

    @Override
    public UserDtos.Response updateProfile(String email, UserDtos.Profile request) {
        User user = findByEmail(email);
        user.setFullName(request.fullName().strip());
        user.setPhone(request.phone());
        if (request.password() != null) {
            user.setPassword(encode(request.password()));
        }
        return userMapper.toResponse(user);
    }

    @Transactional(readOnly = true)
    @Override
    public UserDtos.ResponseList findAll(String query, Role role, Boolean blocked, boolean newestFirst) {
        String term = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        Comparator<User> order = newestFirst ? Comparator.comparing(User::getCreatedAt).reversed()
                : Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER);
        var users = userRepository.findAll().stream()
                .filter(user -> user.getEmail().contains(term) || user.getFullName().toLowerCase(Locale.ROOT).contains(term))
                .filter(user -> role == null || user.getRoles().contains(role))
                .filter(user -> blocked == null || user.isBlocked() == blocked)
                .sorted(order.thenComparing(User::getId))
                .map(userMapper::toResponse)
                .toList();
        return new UserDtos.ResponseList(users, users.size());
    }

    @Override
    public UserDtos.Response updateAccess(String email, Long id, UserDtos.Access request) {
        userRepository.lockAdministration();
        User actor = activeAdmin(email);
        User user = userRepository.findLocked(id).orElseThrow(() -> new EntityNotFoundException("Пользователь не найден"));
        if (actor.getId().equals(id)) {
            throw DomainException.conflict("Изменить собственный доступ нельзя");
        }
        user.setRoles(Set.of(request.role()));
        user.setBlocked(request.blocked());
        if (request.blocked() || request.role() != Role.CLIENT) {
            for (Booking booking : bookingRepository.findByUserIdAndStatusIn(id, BookingStatus.OCCUPYING)) {
                booking.setStatus(BookingStatus.CANCELLED);
                booking.setReason(request.blocked() ? "Учётная запись заблокирована" : "Изменена роль пользователя");
                audit.record(actor.getId(), "BOOKING_CANCELLED", booking.getId());
            }
        }
        audit.record(actor.getId(), "USER_ACCESS_CHANGED", id);
        return userMapper.toResponse(user);
    }

    @Override
    public UserDtos.Response assignTariff(String actor, Long id, UserDtos.TariffAssignment request) {
        User user = getUser(id);
        if (!user.getRoles().contains(Role.CLIENT)) {
            throw DomainException.invalid("Тариф назначается клиенту");
        }
        if (request.until() != null && request.until().isBefore(LocalDate.now(clock))) {
            throw DomainException.invalid("Срок действия тарифа уже истёк");
        }
        user.setTariff(tariffRepository.findById(request.tariffId())
                .orElseThrow(() -> new EntityNotFoundException("Тариф не найден")));
        user.setTariffUntil(request.until());
        audit.record(findByEmail(actor).getId(), "TARIFF_ASSIGNED", id);
        return userMapper.toResponse(user);
    }

    @Override
    public void deleteById(String email, Long id) {
        userRepository.lockAdministration();
        User actor = activeAdmin(email);
        if (actor.getId().equals(id)) {
            throw DomainException.conflict("Удалить собственную учётную запись нельзя");
        }
        userRepository.delete(getUser(id));
        audit.record(actor.getId(), "USER_DELETED", id);
    }

    private User activeAdmin(String email) {
        User actor = findByEmail(email);
        if (actor.isBlocked() || !actor.getRoles().contains(Role.ADMIN)) {
            throw new org.springframework.security.access.AccessDeniedException("Доступ изменился");
        }
        return actor;
    }

    private User getUser(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new EntityNotFoundException("Пользователь не найден"));
    }

    private User findByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new EntityNotFoundException("Пользователь не найден"));
    }

    private String encode(String password) {
        if (password.isBlank() || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw DomainException.invalid("Пароль должен содержать от 8 символов и занимать не более 72 байт");
        }
        return passwordEncoder.encode(password);
    }
}
