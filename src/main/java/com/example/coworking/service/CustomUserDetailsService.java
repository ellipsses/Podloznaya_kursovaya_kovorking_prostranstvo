package com.example.coworking.service;

import com.example.coworking.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {
    private final UserRepository repository;

    @Override
    public UserDetails loadUserByUsername(String username) {
        var user = repository.findByEmail(username.strip().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new UsernameNotFoundException("Пользователь не найден"));
        String[] roles = user.getRoles().stream().map(Enum::name).toArray(String[]::new);
        return new AccountPrincipal(user.getId(), user.getEmail(), user.getPassword(), user.isBlocked(), roles);
    }

    public static final class AccountPrincipal extends User {
        private final Long id;

        AccountPrincipal(Long id, String email, String password, boolean blocked, String[] roles) {
            super(email, password, true, true, true, !blocked,
                    java.util.Arrays.stream(roles)
                            .map(role -> new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_" + role))
                            .toList());
            this.id = id;
        }

        public Long id() {
            return id;
        }
    }
}
