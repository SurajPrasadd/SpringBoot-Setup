package com.sitarabeads.backend.service;

import com.sitarabeads.backend.dto.*;
import com.sitarabeads.backend.entity.Role;
import com.sitarabeads.backend.entity.User;
import com.sitarabeads.backend.entity.UserSession;
import com.sitarabeads.backend.exception.BadRequestException;
import com.sitarabeads.backend.exception.UnauthorizedException;
import com.sitarabeads.backend.repository.RoleRepository;
import com.sitarabeads.backend.repository.UserRepository;
import com.sitarabeads.backend.repository.UserSessionRepository;
import com.sitarabeads.backend.security.CustomUserDetails;
import com.sitarabeads.backend.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserSessionRepository sessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new BadRequestException("Email already registered");
        }

        Set<Role> roles = resolveRoles(request.getRoles());

        User user = User.builder()
                .name(request.getName())
                .email(request.getEmail().trim().toLowerCase())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .roles(roles)
                .build();

        user = userRepository.save(user);
        return issueTokens(user, null);
    }

    @Transactional
    public AuthResponse login(LoginRequest request, HttpServletRequest httpRequest) {
        String email = request.getEmail().trim().toLowerCase();

        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, request.getPassword())
        );

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));

        String userAgent = httpRequest != null ? httpRequest.getHeader("User-Agent") : null;
        return issueTokens(user, userAgent);
    }

    @Transactional
    public AuthResponse refresh(RefreshTokenRequest request) {
        String refreshToken = request.getRefreshToken();

        if (!jwtService.isRefreshToken(refreshToken)) {
            throw new UnauthorizedException("Invalid refresh token type");
        }

        String email = jwtService.extractUsername(refreshToken);
        String sessionIdStr = jwtService.extractSessionId(refreshToken);

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException("User not found"));

        CustomUserDetails userDetails = new CustomUserDetails(user);
        if (!jwtService.isTokenValid(refreshToken, userDetails)) {
            throw new UnauthorizedException("Refresh token expired or invalid");
        }

        UUID sessionId = UUID.fromString(sessionIdStr);
        UserSession session = sessionRepository.findActiveBySessionId(sessionId)
                .orElseThrow(() -> new UnauthorizedException("Session revoked or not found"));

        String tokenHash = hashToken(refreshToken);
        if (session.getRefreshHash() == null || !session.getRefreshHash().equals(tokenHash)) {
            throw new UnauthorizedException("Refresh token mismatch");
        }

        // Rotate: revoke old session
        session.revoke();
        sessionRepository.save(session);

        return issueTokens(user, session.getUserAgent());
    }

    @Transactional
    public void logout(String accessToken) {
        try {
            String sessionIdStr = jwtService.extractSessionId(accessToken);
            sessionRepository.revokeBySessionId(UUID.fromString(sessionIdStr));
        } catch (Exception e) {
            // Idempotent logout
        }
    }

    @Transactional
    public void logoutAll(Integer userId) {
        sessionRepository.revokeAllByUserId(userId);
    }

    private Set<Role> resolveRoles(Set<String> roleNames) {
        if (roleNames == null || roleNames.isEmpty()) {
            roleNames = Set.of("USER");
        }

        Set<String> normalized = roleNames.stream()
                .filter(r -> r != null && !r.isBlank())
                .map(String::toUpperCase)
                .collect(Collectors.toSet());

        if (normalized.isEmpty()) {
            normalized = Set.of("USER");
        }

        Set<Role> roles = new HashSet<>();
        for (String name : normalized) {
            Role role = roleRepository.findByName(name)
                    .orElseGet(() -> roleRepository.save(
                            Role.builder().name(name).description("Auto-created role: " + name).build()
                    ));
            roles.add(role);
        }
        return roles;
    }

    private AuthResponse issueTokens(User user, String userAgent) {
        CustomUserDetails userDetails = new CustomUserDetails(user);
        String sessionId = jwtService.generateSessionId();

        String accessToken = jwtService.generateAccessToken(userDetails, sessionId);
        String refreshToken = jwtService.generateRefreshToken(userDetails, sessionId);

        UserSession session = UserSession.builder()
                .sessionId(UUID.fromString(sessionId))
                .user(user)
                .refreshHash(hashToken(refreshToken))
                .userAgent(userAgent)
                .expiresAt(Instant.now().plusMillis(jwtService.getRefreshTokenExpirationMs()))
                .build();

        sessionRepository.save(session);

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(jwtService.getAccessTokenExpirationSeconds())
                .user(UserResponse.from(user))
                .build();
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}
