package com.artcenter.identity.application;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JwtTokenServiceTest {

    @Test
    void issuedAccessTokenCanBeParsed() {
        JwtTokenService jwtTokenService = new JwtTokenService(
                "test-only-jwt-secret-key-please-change-32b",
                15,
                7
        );
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        JwtTokenService.IssuedToken token = jwtTokenService.issueAccessToken(userId, Set.of("BUYER"), sessionId);

        JwtTokenService.AuthenticatedJwt parsed = jwtTokenService.parseAccessToken(token.value());
        assertThat(parsed.userId()).isEqualTo(userId);
        assertThat(parsed.roles()).containsExactly("BUYER");
        assertThat(parsed.sessionId()).isEqualTo(sessionId);
    }

    @Test
    void refreshTokenCannotBeParsedAsAnAccessToken() {
        JwtTokenService jwtTokenService = new JwtTokenService(
                "test-only-jwt-secret-key-please-change-32b",
                15,
                7
        );
        UUID userId = UUID.randomUUID();
        JwtTokenService.IssuedToken refresh = jwtTokenService.issueRefreshToken(userId);

        assertThat(jwtTokenService.parseRefreshToken(refresh.value())).isEqualTo(userId);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jwtTokenService.parseAccessToken(refresh.value()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
