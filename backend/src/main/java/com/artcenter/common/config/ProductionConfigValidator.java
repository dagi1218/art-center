package com.artcenter.common.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Startup guard for the {@code prod} Spring profile ensuring development defaults
 * and placeholder secrets cannot be used in production deployments (ART-109).
 */
@Component
@Profile("prod")
public class ProductionConfigValidator implements ApplicationRunner {

    private static final int MIN_JWT_SECRET_LENGTH = 32;
    private static final Set<String> FORBIDDEN_DEV_VALUES = Set.of(
            "dev-only-jwt-secret-key-please-change-at-least-32-bytes",
            "dev-internal-token-change-me",
            "artcenter_dev_password",
            "replace-with-a-256-bit-random-secret-at-least-32-chars-long",
            "replace-with-shared-internal-service-secret"
    );

    private final String jwtSecret;
    private final String discoveryInternalToken;
    private final String dbPassword;
    private final String corsAllowedOrigins;

    public ProductionConfigValidator(
            @Value("${artcenter.security.jwt-secret:}") String jwtSecret,
            @Value("${artcenter.discovery.internal-token:}") String discoveryInternalToken,
            @Value("${spring.datasource.password:}") String dbPassword,
            @Value("${artcenter.cors.allowed-origins:}") String corsAllowedOrigins
    ) {
        this.jwtSecret = jwtSecret;
        this.discoveryInternalToken = discoveryInternalToken;
        this.dbPassword = dbPassword;
        this.corsAllowedOrigins = corsAllowedOrigins;
    }

    @Override
    public void run(ApplicationArguments args) {
        validateSecret("JWT_SECRET", jwtSecret, MIN_JWT_SECRET_LENGTH);
        validateSecret("DISCOVERY_INTERNAL_TOKEN", discoveryInternalToken, 16);
        validateSecret("DB_PASSWORD", dbPassword, 8);
        if (corsAllowedOrigins == null || corsAllowedOrigins.isBlank()
                || corsAllowedOrigins.contains("*")) {
            throw new IllegalStateException(
                    "Production configuration error: CORS_ALLOWED_ORIGINS must specify explicit origin(s)."
            );
        }
    }

    private void validateSecret(String envName, String value, int minLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "Production configuration error: " + envName + " must not be blank."
            );
        }
        String trimmed = value.trim();
        if (FORBIDDEN_DEV_VALUES.contains(trimmed) || trimmed.length() < minLength) {
            throw new IllegalStateException(
                    "Production configuration error: " + envName
                            + " uses a development default or is shorter than " + minLength + " characters."
            );
        }
    }
}
