package com.sitarabeads.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;

@Configuration
public class PublicResultsConfig implements WebMvcConfigurer {

    @Value("${app.bulk-import.public-dir:./data/public-results}")
    private String publicDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = Path.of(publicDir).toAbsolutePath().normalize().toUri().toString();
        if (!location.endsWith("/")) {
            location += "/"; // needed when the folder does not exist yet
        }
        registry.addResourceHandler("/public/results/**")
                .addResourceLocations(location);
    }
}