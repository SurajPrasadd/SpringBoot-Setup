package com.sitarabeads.backend.config.handler;

import com.sitarabeads.backend.entity.Role;
import com.sitarabeads.backend.entity.User;
import com.sitarabeads.backend.repository.RoleRepository;
import com.sitarabeads.backend.repository.UserRepository;
import com.sitarabeads.backend.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class OAuth2AuthenticationSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserService userService;

    @Value("${app.oauth2.success-redirect-url}")
    private String successRedirectUrl;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws IOException {

        OAuth2User oAuth2User = (OAuth2User) authentication.getPrincipal();

        String email   = oAuth2User.getAttribute("email");
        String name    = oAuth2User.getAttribute("name");
        String googleId = oAuth2User.getAttribute("sub");
        String picture = oAuth2User.getAttribute("picture");

        // Fetch existing USER role
        Role userRole = roleRepository.findByName("USER")
                .orElseThrow(() ->
                        new RuntimeException("USER role not found")
                );

        User newUser = User.builder()
                .name(name)
                .email(email.trim().toLowerCase())
                .passwordHash("")
                .roles(new HashSet<>(Set.of(userRole)))
                .build();

        userRepository.save(newUser);

        String targetUrl = UriComponentsBuilder
                .fromUriString(successRedirectUrl)
               // .queryParam("token", accessToken)
              //  .queryParam("refreshToken", refreshToken)
                .build()
                .toUriString();

        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        response.getWriter().write("""
                {
                    "status": "success",
                    "message": "Login successful",
                    "email": "%s",
                    "name": "%s"
                }
                """.formatted(email, name));

        //getRedirectStrategy().sendRedirect(request, response, targetUrl);
    }

    /*

 spring:
  security:
    oauth2:
      client:
        registration:

          google:
            client-id: ${GOOGLE_CLIENT_ID}
            client-secret: ${GOOGLE_CLIENT_SECRET}
            scope:
              - email
              - profile
            redirect-uri: "{baseUrl}/login/oauth2/code/{registrationId}"

          github:
            client-id: ${GITHUB_CLIENT_ID}
            client-secret: ${GITHUB_CLIENT_SECRET}
            scope:
              - user:email
              - read:user
            redirect-uri: "{baseUrl}/login/oauth2/code/{registrationId}"

          facebook:
            client-id: ${FACEBOOK_CLIENT_ID}
            client-secret: ${FACEBOOK_CLIENT_SECRET}
            scope:
              - email
              - public_profile
            redirect-uri: "{baseUrl}/login/oauth2/code/{registrationId}"

        provider:
          google:
            issuer-uri: https://accounts.google.com

          github:
            authorization-uri: https://github.com/login/oauth/authorize
            token-uri: https://github.com/login/oauth/access_token
            user-info-uri: https://api.github.com/user
            user-name-attribute: id

          facebook:
            authorization-uri: https://www.facebook.com/v19.0/dialog/oauth
            token-uri: https://graph.facebook.com/v19.0/oauth/access_token
            user-info-uri: https://graph.facebook.com/me?fields=id,name,email,picture
            user-name-attribute: id

@Getter
@Builder
public class OAuthUserInfo {

    private String provider;

    private String providerUserId;

    private String email;

    private String name;

    private String profilePicture;
}

String provider =
            authentication.getAuthorizedClientRegistrationId();

    Map<String, Object> attributes =
            authentication.getPrincipal().getAttributes();

        return switch (provider) {

        case "google" -> OAuthUserInfo.builder()
                .provider(provider)
                .providerUserId((String) attributes.get("sub"))
                .email((String) attributes.get("email"))
                .name((String) attributes.get("name"))
                .profilePicture((String) attributes.get("picture"))
                .build();

        case "github" -> OAuthUserInfo.builder()
                .provider(provider)
                .providerUserId(String.valueOf(attributes.get("id")))
                .email((String) attributes.get("email"))
                .name((String) attributes.get("name"))
                .profilePicture((String) attributes.get("avatar_url"))
                .build();

        case "facebook" -> OAuthUserInfo.builder()
                .provider(provider)
                .providerUserId((String) attributes.get("id"))
                .email((String) attributes.get("email"))
                .name((String) attributes.get("name"))
                .profilePicture(null)
                .build();

        default -> throw new IllegalArgumentException(
                "Unsupported OAuth provider: " + provider
        );
    };*/
}
