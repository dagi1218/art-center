package com.artcenter.identity.application;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Issues and validates HMAC JWTs for the ART-16/ART-18 cookie session.
 */
@Service
public class JwtTokenService {

    public static final String ACCESS_COOKIE = "artcenter_access";
    public static final String REFRESH_COOKIE = "artcenter_refresh";
    static final String ACCESS_TYPE = "access";
    static final String REFRESH_TYPE = "refresh";

    private final byte[] secret;
    private final Duration accessLifetime;
    private final Duration refreshLifetime;

    public JwtTokenService(
            @Value("${artcenter.security.jwt-secret}") String jwtSecret,
            @Value("${artcenter.security.access-expiration-minutes:15}") long accessExpirationMinutes,
            @Value("${artcenter.security.refresh-expiration-days:7}") long refreshExpirationDays
    ) {
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 bytes.");
        }
        this.secret = jwtSecret.getBytes(StandardCharsets.UTF_8);
        this.accessLifetime = Duration.ofMinutes(accessExpirationMinutes);
        this.refreshLifetime = Duration.ofDays(refreshExpirationDays);
    }

    public IssuedToken issueAccessToken(UUID userId, Set<String> roles, UUID sessionId) {
        return issue(userId, roles, ACCESS_TYPE, accessLifetime, sessionId);
    }

    public IssuedToken issueRefreshToken(UUID userId) {
        return issue(userId, Set.of(), REFRESH_TYPE, refreshLifetime, null);
    }

    public AuthenticatedJwt parseAccessToken(String token) {
        JWTClaimsSet claims = parse(token, ACCESS_TYPE);
        List<String> roles = claims.getClaim("roles") instanceof List<?> raw
                ? raw.stream().map(String::valueOf).toList()
                : List.of();
        return new AuthenticatedJwt(
                UUID.fromString(claims.getSubject()),
                Set.copyOf(roles),
                sessionId(claims)
        );
    }

    public UUID parseRefreshToken(String token) {
        return UUID.fromString(parse(token, REFRESH_TYPE).getSubject());
    }

    public Duration accessLifetime() {
        return accessLifetime;
    }

    public Duration refreshLifetime() {
        return refreshLifetime;
    }

    private IssuedToken issue(UUID userId, Set<String> roles, String type, Duration lifetime, UUID sessionId) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(lifetime);
        try {
            JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
                    .subject(userId.toString())
                    .jwtID(UUID.randomUUID().toString())
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(expiresAt))
                    .claim("typ", type)
                    .claim("roles", List.copyOf(roles));
            if (sessionId != null) {
                builder.claim("sid", sessionId.toString());
            }
            JWTClaimsSet claims = builder.build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(secret));
            return new IssuedToken(jwt.serialize(), expiresAt);
        } catch (JOSEException ex) {
            throw new IllegalStateException("Unable to issue JWT.", ex);
        }
    }

    private JWTClaimsSet parse(String token, String expectedType) {
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!jwt.verify(new MACVerifier(secret))) {
                throw new IllegalArgumentException("Invalid token signature.");
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Date expiration = claims.getExpirationTime();
            if (expiration == null || expiration.toInstant().isBefore(Instant.now())) {
                throw new IllegalArgumentException("Token has expired.");
            }
            if (!expectedType.equals(claims.getStringClaim("typ"))) {
                throw new IllegalArgumentException("Unexpected token type.");
            }
            return claims;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid token.", ex);
        }
    }

    private UUID sessionId(JWTClaimsSet claims) {
        try {
            String sid = claims.getStringClaim("sid");
            if (sid == null || sid.isBlank()) {
                throw new IllegalArgumentException("Access token is missing a session id.");
            }
            return UUID.fromString(sid);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid token.", ex);
        }
    }

    public record IssuedToken(String value, Instant expiresAt) {
    }

    public record AuthenticatedJwt(UUID userId, Set<String> roles, UUID sessionId) {
    }
}
