package com.sitarabeads.backend.config;

import com.sitarabeads.backend.security.CustomUserDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

@Configuration
public class JpaConfig {

    /**
     * Supplies the current authenticated user id for {@code @CreatedBy} / {@code @LastModifiedBy}.
     * Returns empty when there is no authenticated user (system/bootstrap inserts → null FK).
     */
    @Bean
    public AuditorAware<Integer> auditorAware() {
        return () -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth == null || !auth.isAuthenticated() || auth.getPrincipal() == null
                    || "anonymousUser".equals(auth.getPrincipal())) {
                return Optional.empty();
            }
            Object principal = auth.getPrincipal();
            if (principal instanceof CustomUserDetails custom) {
                return Optional.ofNullable(custom.getId());
            }
            return Optional.empty();
        };
    }
}
