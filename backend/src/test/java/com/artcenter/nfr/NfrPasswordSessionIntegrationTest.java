package com.artcenter.nfr;

import com.artcenter.identity.application.JwtTokenService;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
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

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NfrPasswordSessionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Test
    void storedPasswordsUseBcryptCostTwelveAndNeverAppearInResponses() throws Exception {
        String email = NfrIntegrationSupport.uniqueEmail("nfr-hash");
        UserAccount user = NfrIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "BUYER");

        UserAccount stored = userAccountRepository.findById(user.getId()).orElseThrow();
        assertThat(stored.getPasswordHash()).matches("^\\$2[aby]\\$12\\$.+");
        assertThat(stored.getPasswordHash()).doesNotContain(NfrIntegrationSupport.PASSWORD);
        assertThat(passwordEncoder.matches(NfrIntegrationSupport.PASSWORD, stored.getPasswordHash())).isTrue();

        MvcResult login = NfrIntegrationSupport.login(mockMvc, email);
        assertThat(login.getResponse().getContentAsString())
                .doesNotContain(NfrIntegrationSupport.PASSWORD, stored.getPasswordHash());
        mockMvc.perform(get("/api/v1/auth/me").cookie(login.getResponse().getCookie("artcenter_access")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void sessionCookiesAreHttpOnlySameSiteAndOmittedFromJson() throws Exception {
        String email = NfrIntegrationSupport.uniqueEmail("nfr-cookie");
        NfrIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "BUYER");

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + NfrIntegrationSupport.PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(cookie().httpOnly("artcenter_access", true))
                .andExpect(cookie().httpOnly("artcenter_refresh", true))
                .andExpect(cookie().exists("artcenter_access"))
                .andExpect(cookie().exists("artcenter_refresh"))
                .andReturn();

        Cookie access = login.getResponse().getCookie("artcenter_access");
        Cookie refresh = login.getResponse().getCookie("artcenter_refresh");
        assertThat(access).isNotNull();
        assertThat(refresh).isNotNull();
        assertThat(access.getAttribute("SameSite")).isEqualToIgnoringCase("Lax");
        assertThat(refresh.getAttribute("SameSite")).isEqualToIgnoringCase("Lax");
        assertThat(login.getResponse().getContentAsString())
                .doesNotContain(access.getValue(), refresh.getValue(), "accessToken", "refreshToken");
    }

    @Test
    void accessTokensAreSignedBoundToASessionAndRejectedWhenTampered() throws Exception {
        String email = NfrIntegrationSupport.uniqueEmail("nfr-jwt");
        UserAccount user = NfrIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "BUYER");

        JwtTokenService.IssuedToken issued = jwtTokenService.issueAccessToken(
                user.getId(), Set.of("BUYER"), UUID.randomUUID());
        SignedJWT parsed = SignedJWT.parse(issued.value());
        assertThat(parsed.getHeader().getAlgorithm().getName()).isEqualTo("HS256");
        assertThat(jwtTokenService.parseAccessToken(issued.value()).userId()).isEqualTo(user.getId());

        String tampered = issued.value().substring(0, issued.value().length() - 4) + "abcd";
        mockMvc.perform(get("/api/v1/auth/me").cookie(new Cookie("artcenter_access", tampered)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me").cookie(new Cookie("artcenter_access", issued.value())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutAndRefreshRotationInvalidateThePreviousSession() throws Exception {
        String email = NfrIntegrationSupport.uniqueEmail("nfr-rotate");
        NfrIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "BUYER");

        MvcResult login = NfrIntegrationSupport.login(mockMvc, email);
        Cookie access = login.getResponse().getCookie("artcenter_access");
        Cookie refresh = login.getResponse().getCookie("artcenter_refresh");

        MvcResult rotated = mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh))
                .andExpect(status().isOk())
                .andReturn();
        Cookie newAccess = rotated.getResponse().getCookie("artcenter_access");
        Cookie newRefresh = rotated.getResponse().getCookie("artcenter_refresh");
        assertThat(newRefresh.getValue()).isNotEqualTo(refresh.getValue());

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me").cookie(newAccess))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/logout").cookie(newAccess, newRefresh))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/auth/me").cookie(newAccess))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/conversations").cookie(access))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void jwtSecretsShorterThanThirtyTwoBytesAreRejected() {
        assertThatThrownBy(() -> new JwtTokenService("too-short-secret", 15, 7))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }
}
