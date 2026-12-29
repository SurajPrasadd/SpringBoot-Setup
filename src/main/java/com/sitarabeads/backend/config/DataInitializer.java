package com.sitarabeads.backend.config;

import com.sitarabeads.backend.entity.BasicAuthClient;
import com.sitarabeads.backend.entity.Role;
import com.sitarabeads.backend.repository.BasicAuthClientRepository;
import com.sitarabeads.backend.repository.RoleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Seeds default roles and a sample Basic Auth client for /api/v1/auth/refresh.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements CommandLineRunner {

    private final RoleRepository roleRepository;
    private final BasicAuthClientRepository basicAuthClientRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        seedRole("USER", "Default user role");
        seedRole("ADMIN", "Administrator role");
        seedBasicAuthClient();
    }

    private void seedRole(String name, String description) {
        if (!roleRepository.existsByName(name)) {
            roleRepository.save(Role.builder()
                    .name(name)
                    .description(description)
                    .build());
            log.info("Seeded role: {}", name);
        }
    }

    /**
     * Dev sample client:
     *   clientId:     mobile-app
     *   clientSecret: change-me-refresh-secret
     * Patterns (multiple rows, same credentials):
     *   /api/v1/auth/refresh
     *   /api/v1/auth/**
     */
    private void seedBasicAuthClient() {
        String clientId = "mobile-app";
        if (basicAuthClientRepository.existsByClientId(clientId)) {
            return;
        }
        String hash = passwordEncoder.encode("change-me-refresh-secret");
        basicAuthClientRepository.save(BasicAuthClient.builder()
                .clientId(clientId)
                .clientSecret(hash)
                .pattern("/api/v1/auth/refresh")
                .build());
        basicAuthClientRepository.save(BasicAuthClient.builder()
                .clientId(clientId)
                .clientSecret(hash)
                .pattern("/api/v1/auth/**")
                .build());
        log.info("Seeded BasicAuthClient clientId={} patterns=[/api/v1/auth/refresh, /api/v1/auth/**]", clientId);
    }
}
