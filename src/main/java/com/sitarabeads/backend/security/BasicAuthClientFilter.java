package com.sitarabeads.backend.security;

import com.sitarabeads.backend.entity.BasicAuthClient;
import com.sitarabeads.backend.repository.BasicAuthClientRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

/**
 * Validates HTTP Basic credentials against {@code basic_auth_clients}.
 * The request path must match at least one {@code pattern} row for that clientId.
 * On success, sets an authentication with authority {@code ROLE_BASIC_CLIENT}.
 */
@Component
@RequiredArgsConstructor
public class BasicAuthClientFilter extends OncePerRequestFilter {

    public static final String ROLE_BASIC_CLIENT = "ROLE_BASIC_CLIENT";

    private final BasicAuthClientRepository clientRepository;
    private final PasswordEncoder passwordEncoder;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        // Only act when no auth is set yet and Authorization is Basic
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            String header = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (header != null && header.regionMatches(true, 0, "Basic ", 0, 6)) {
                try {
                    // Path without the context path, so patterns like /api/v1/** still match
                    String path = request.getRequestURI()
                            .substring(request.getContextPath().length());
                    authenticateBasic(header.substring(6).trim(), path);
                } catch (Exception ex) {
                    // Leave context empty; security rules will reject if auth is required
                    logger.debug("Basic client auth failed: " + ex.getMessage());
                }
            }
        }

        filterChain.doFilter(request, response);
    }

    private void authenticateBasic(String base64Credentials, String requestPath) {
        String decoded = new String(
                Base64.getDecoder().decode(base64Credentials), StandardCharsets.UTF_8);
        int colon = decoded.indexOf(':');
        if (colon < 1) {
            return;
        }
        String clientId = decoded.substring(0, colon);
        String rawSecret = decoded.substring(colon + 1);

        List<BasicAuthClient> clients = clientRepository.findByClientId(clientId);

        // Check the cheap path pattern first, then the slow password hash
        boolean allowed = clients.stream()
                .filter(c -> c.getPattern() != null
                        && pathMatcher.match(c.getPattern(), requestPath))
                .anyMatch(c -> passwordEncoder.matches(rawSecret, c.getClientSecret()));
        if (!allowed) {
            return;
        }

        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                clientId,
                null,
                List.of(new SimpleGrantedAuthority(ROLE_BASIC_CLIENT))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}