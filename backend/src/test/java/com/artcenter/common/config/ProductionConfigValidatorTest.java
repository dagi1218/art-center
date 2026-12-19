package com.artcenter.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductionConfigValidatorTest {

    @Test
    void rejectsDevelopmentDefaultsAndShortSecretsInProd() {
        ProductionConfigValidator withDevJwt = new ProductionConfigValidator(
                "dev-only-jwt-secret-key-please-change-at-least-32-bytes",
                "strong-prod-discovery-token-1234",
                "strong-prod-db-pw",
                "https://artcenter.et"
        );
        assertThatThrownBy(() -> withDevJwt.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");

        ProductionConfigValidator withDevToken = new ProductionConfigValidator(
                "0123456789abcdef0123456789abcdef01234567",
                "dev-internal-token-change-me",
                "strong-prod-db-pw",
                "https://artcenter.et"
        );
        assertThatThrownBy(() -> withDevToken.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DISCOVERY_INTERNAL_TOKEN");

        ProductionConfigValidator withWildcardCors = new ProductionConfigValidator(
                "0123456789abcdef0123456789abcdef01234567",
                "strong-prod-discovery-token-1234",
                "strong-prod-db-pw",
                "*"
        );
        assertThatThrownBy(() -> withWildcardCors.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CORS_ALLOWED_ORIGINS");
    }

    @Test
    void acceptsExplicitProductionConfiguration() {
        ProductionConfigValidator valid = new ProductionConfigValidator(
                "0123456789abcdef0123456789abcdef01234567",
                "prod-internal-service-secret-xyz",
                "StrongProdDatabasePassword99",
                "https://artcenter.example.com"
        );

        assertThatCode(() -> valid.run(new DefaultApplicationArguments()))
                .doesNotThrowAnyException();
    }
}
