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
import com.sitarabeads.backend.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String EMAIL = "asha@example.com";
    private static final UUID SESSION_ID = UUID.randomUUID();

    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock UserSessionRepository sessionRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock AuthenticationManager authenticationManager;
    @InjectMocks AuthService authService;

    @Test
    void registerCreatesUserWithDefaultRole() {
        RegisterRequest request = mock(RegisterRequest.class);
        when(request.getName()).thenReturn("Asha");
        when(request.getEmail()).thenReturn(EMAIL);
        when(request.getPassword()).thenReturn("secret123");
        when(request.getRoles()).thenReturn(null);
        Role userRole = Role.builder().name("USER").build();
        when(roleRepository.findByName("USER")).thenReturn(Optional.of(userRole));
        when(passwordEncoder.encode("secret123")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
        stubTokens();

        AuthResponse response = authService.register(request);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo(EMAIL);
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("hashed");
        assertThat(saved.getValue().getRoles()).containsExactly(userRole);
        assertThat(response.getAccessToken()).isEqualTo("access");
        assertThat(response.getRefreshToken()).isEqualTo("new-refresh");
        verify(sessionRepository).save(any(UserSession.class));
    }

    @Test
    void registerRejectsExistingEmail() {
        RegisterRequest request = mock(RegisterRequest.class);
        when(request.getEmail()).thenReturn(EMAIL);
        when(userRepository.existsByEmail(EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(BadRequestException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void loginNormalizesEmailAndIssuesTokens() {
        LoginRequest request = mock(LoginRequest.class);
        when(request.getEmail()).thenReturn("  ASHA@Example.com ");
        when(request.getPassword()).thenReturn("secret123");
        HttpServletRequest http = mock(HttpServletRequest.class);
        when(http.getHeader("User-Agent")).thenReturn("JUnit");
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user()));
        stubTokens();

        AuthResponse response = authService.login(request, http);

        assertThat(response.getAccessToken()).isEqualTo("access");
        verify(authenticationManager).authenticate(any());
    }

    @Test
    void loginWithBadPasswordCreatesNoSession() {
        LoginRequest request = mock(LoginRequest.class);
        when(request.getEmail()).thenReturn(EMAIL);
        when(request.getPassword()).thenReturn("wrong");
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("bad"));

        assertThatThrownBy(() -> authService.login(request, null))
                .isInstanceOf(BadCredentialsException.class);
        verifyNoInteractions(sessionRepository);
    }

    @Test
    void refreshRejectsNonRefreshToken() {
        RefreshTokenRequest request = refreshRequest("access-token");
        when(jwtService.isRefreshToken("access-token")).thenReturn(false);

        assertThatThrownBy(() -> authService.refresh(request))
                .isInstanceOf(UnauthorizedException.class);
        verifyNoInteractions(sessionRepository);
    }

    @Test
    void refreshRevokesOldSessionAndIssuesNewTokens() throws Exception {
        RefreshTokenRequest request = refreshRequest("old-refresh");
        stubValidRefreshToken("old-refresh");
        UserSession session = mock(UserSession.class);
        when(session.getRefreshHash()).thenReturn(sha256("old-refresh"));
        when(sessionRepository.findActiveBySessionId(SESSION_ID))
                .thenReturn(Optional.of(session));
        stubTokens();

        AuthResponse response = authService.refresh(request);

        verify(session).revoke();
        verify(sessionRepository).save(session);
        assertThat(response.getRefreshToken()).isEqualTo("new-refresh");
    }

    @Test
    void refreshRejectsTokenWithDifferentHash() {
        RefreshTokenRequest request = refreshRequest("old-refresh");
        stubValidRefreshToken("old-refresh");
        UserSession session = mock(UserSession.class);
        when(session.getRefreshHash()).thenReturn("some-other-hash");
        when(sessionRepository.findActiveBySessionId(SESSION_ID))
                .thenReturn(Optional.of(session));

        assertThatThrownBy(() -> authService.refresh(request))
                .isInstanceOf(UnauthorizedException.class);
        verify(session, never()).revoke();
    }

    @Test
    void logoutRevokesSession() {
        when(jwtService.extractSessionId("access")).thenReturn(SESSION_ID.toString());

        authService.logout("access");

        verify(sessionRepository).revokeBySessionId(SESSION_ID);
    }

    @Test
    void logoutIgnoresInvalidToken() {
        when(jwtService.extractSessionId("junk")).thenThrow(new IllegalArgumentException());

        authService.logout("junk");

        verifyNoInteractions(sessionRepository);
    }

    @Test
    void logoutAllRevokesEverySessionOfUser() {
        authService.logoutAll(7);

        verify(sessionRepository).revokeAllByUserId(7);
    }

    private User user() {
        return User.builder()
                .name("Asha")
                .email(EMAIL)
                .passwordHash("hashed")
                .roles(new HashSet<>(Set.of(Role.builder().name("USER").build())))
                .build();
    }

    private RefreshTokenRequest refreshRequest(String token) {
        RefreshTokenRequest request = mock(RefreshTokenRequest.class);
        when(request.getRefreshToken()).thenReturn(token);
        return request;
    }

    private void stubValidRefreshToken(String token) {
        when(jwtService.isRefreshToken(token)).thenReturn(true);
        when(jwtService.extractUsername(token)).thenReturn(EMAIL);
        when(jwtService.extractSessionId(token)).thenReturn(SESSION_ID.toString());
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user()));
        when(jwtService.isTokenValid(eq(token), any())).thenReturn(true);
    }

    private void stubTokens() {
        String newSessionId = UUID.randomUUID().toString();
        when(jwtService.generateSessionId()).thenReturn(newSessionId);
        when(jwtService.generateAccessToken(any(), eq(newSessionId))).thenReturn("access");
        when(jwtService.generateRefreshToken(any(), eq(newSessionId))).thenReturn("new-refresh");
    }

    private String sha256(String value) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hash);
    }
}