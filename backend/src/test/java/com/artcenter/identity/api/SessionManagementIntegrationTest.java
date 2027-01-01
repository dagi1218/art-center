package com.artcenter.identity.api;

import com.artcenter.identity.application.JwtTokenService;
import com.artcenter.identity.domain.RefreshToken;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.RefreshTokenRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SessionManagementIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void refreshIssuesANewAccessCookieAndKeepsTheProtectedRequestAuthenticated() throws Exception {
        createActiveBuyer("refresh-session@example.com", "StrongPassword123!");
        MvcResult login = login("refresh-session@example.com");
        Cookie refreshCookie = login.getResponse().getCookie("artcenter_refresh");

        MvcResult refreshed = mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("refresh-session@example.com"))
                .andExpect(cookie().httpOnly("artcenter_access", true))
                .andExpect(cookie().httpOnly("artcenter_refresh", true))
                .andReturn();

        Cookie newAccess = refreshed.getResponse().getCookie("artcenter_access");
        Cookie newRefresh = refreshed.getResponse().getCookie("artcenter_refresh");
        assertThat(newRefresh.getValue()).isNotEqualTo(refreshCookie.getValue());

        mockMvc.perform(get("/api/v1/institutions/mine").cookie(newAccess))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void logoutRevokesTheSessionSoTheOldAccessCookieCannotCallProtectedOperations() throws Exception {
        createActiveBuyer("logout-session@example.com", "StrongPassword123!");
        MvcResult login = login("logout-session@example.com");
        Cookie accessCookie = login.getResponse().getCookie("artcenter_access");
        Cookie refreshCookie = login.getResponse().getCookie("artcenter_refresh");

        mockMvc.perform(get("/api/v1/institutions/mine").cookie(accessCookie))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/logout").cookie(accessCookie, refreshCookie))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("artcenter_access", 0))
                .andExpect(cookie().maxAge("artcenter_refresh", 0));

        mockMvc.perform(get("/api/v1/institutions/mine").cookie(accessCookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isUnauthorized());
        assertThat(refreshTokenRepository.findAll())
                .filteredOn(token -> token.getRevokedAt() != null)
                .isNotEmpty();
    }

    @Test
    void missingRefreshCookieAndExpiredAccessCookieAreRejected() throws Exception {
        createActiveBuyer("expired-session@example.com", "StrongPassword123!");
        MvcResult login = login("expired-session@example.com");
        Cookie accessCookie = login.getResponse().getCookie("artcenter_access");
        JwtTokenService.AuthenticatedJwt parsed = new JwtTokenService(
                "test-only-jwt-secret-key-please-change-32b",
                15,
                7
        ).parseAccessToken(accessCookie.getValue());

        mockMvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isUnauthorized());

        Cookie expiredAccess = new Cookie("artcenter_access", expiredAccessToken(parsed.userId(), parsed.sessionId()));
        mockMvc.perform(get("/api/v1/institutions/mine").cookie(expiredAccess))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredRefreshTokenCannotRenewTheSession() throws Exception {
        UserAccount user = createActiveBuyer("expired-refresh@example.com", "StrongPassword123!");
        MvcResult login = login("expired-refresh@example.com");
        Cookie refreshCookie = login.getResponse().getCookie("artcenter_refresh");
        RefreshToken stored = refreshTokenRepository.findAll().stream()
                .filter(token -> token.getUserId().equals(user.getId()) && token.getRevokedAt() == null)
                .findFirst()
                .orElseThrow();
        refreshTokenRepository.delete(stored);
        refreshTokenRepository.save(new RefreshToken(
                stored.getId(),
                stored.getUserId(),
                sha256(refreshCookie.getValue()),
                Instant.now().minusSeconds(30)
        ));

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get("/api/v1/institutions/mine").cookie(login.getResponse().getCookie("artcenter_access")))
                .andExpect(status().isUnauthorized());
    }

    private MvcResult login(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    private UserAccount createActiveBuyer(String email, String password) {
        UUID id = UUID.randomUUID();
        UserAccount user = new UserAccount(
                id,
                email,
                "+2519" + String.format("%08d", Math.floorMod(id.hashCode(), 100_000_000)),
                "Abebe",
                "Bikila",
                true,
                true,
                "ACTIVE"
        );
        user.setPasswordHash(passwordEncoder.encode(password));
        userAccountRepository.save(user);
        userRoleRepository.save(new UserRole(UUID.randomUUID(), id, "BUYER", "ACTIVE"));
        return user;
    }

    private String expiredAccessToken(UUID userId, UUID sessionId) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(userId.toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now.minusSeconds(120)))
                .expirationTime(Date.from(now.minusSeconds(30)))
                .claim("typ", "access")
                .claim("roles", List.of("BUYER"))
                .claim("sid", sessionId.toString())
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner("test-only-jwt-secret-key-please-change-32b".getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }

    private String sha256(String rawValue) throws Exception {
        byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(rawValue.getBytes(StandardCharsets.UTF_8));
        return java.util.HexFormat.of().formatHex(digest);
    }
}
