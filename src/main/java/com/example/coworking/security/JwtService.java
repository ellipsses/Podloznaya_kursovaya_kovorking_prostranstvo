package com.example.coworking.security;

import com.example.coworking.model.Role;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class JwtService {
    private final SecretKey secretKey;

    public JwtService(@org.springframework.beans.factory.annotation.Value("${coworking.jwt-secret:}") String secret) {
        if (secret.isBlank()) {
            secretKey = Jwts.SIG.HS256.key().build();
        } else {
            secretKey = Keys.hmacShaKeyFor(secret.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    public String generateToken(String username, Set<Role> roles) {
        return generateToken(username, roles, null);
    }

    public String generateToken(String username, Set<Role> roles, Long accountId) {
        List<String> roleNames = roles.stream()
                .map(Enum::name)
                .toList();
        return Jwts.builder()
                .subject(username)
                .claim("roles", roleNames)
                .claim("accountId", accountId)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 1000 * 60 * 60)) // 1 час
                .signWith(secretKey)
                .compact();
    }
    public String extractUsername(String token) {
        return parseClaims(token).getSubject();
    }
    public boolean validateToken(String token, UserDetails userDetails) {
        final String username = extractUsername(token);
        boolean sameAccount = !(userDetails instanceof com.example.coworking.service.CustomUserDetailsService.AccountPrincipal account)
                || account.id().equals(parseClaims(token).get("accountId", Long.class));
        return username.equals(userDetails.getUsername()) && userDetails.isAccountNonLocked()
                && userDetails.isEnabled() && sameAccount && !isTokenExpired(token);
    }
    private boolean isTokenExpired(String token) {
        return parseClaims(token).getExpiration().before(new Date());
    }
    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
    @SuppressWarnings("unchecked")
    public Set<Role> extractRoles(String token) {
        List<String> roleNames = parseClaims(token).get("roles", List.class);
        return roleNames.stream()
                .map(Role::valueOf)
                .collect(Collectors.toSet());
    }
}