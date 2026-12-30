package com.sitarabeads.backend.config.handler;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;

@Slf4j
@Component
public class OAuth2AuthenticationFailureHandler extends SimpleUrlAuthenticationFailureHandler {

    @Value("${app.oauth2.success-redirect-url}")
    private String successRedirectUrl;

    @Override
    public void onAuthenticationFailure(HttpServletRequest request,
                                        HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {

        log.error("Google login failed: {}", exception.getMessage());

        String loginUrl = successRedirectUrl.replace("/oauth2/success", "/login");

        String targetUrl = UriComponentsBuilder
                .fromUriString(loginUrl)
                .queryParam("error", "google_login_failed")
                .build()
                .toUriString();

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");

        response.getWriter().write("""
                {
                    "status": "failure",
                    "message": "OAuth2 authentication failed"
                }
                """);
       // getRedirectStrategy().sendRedirect(request, response, targetUrl);
    }
}
