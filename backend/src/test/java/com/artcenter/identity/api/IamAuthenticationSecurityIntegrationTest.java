package com.artcenter.identity.api;

import com.artcenter.common.ports.EmailSenderPort;
import com.artcenter.common.ports.SmsSenderPort;
import com.artcenter.identity.application.GoogleOAuthService;
import com.artcenter.identity.application.GoogleProfile;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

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
class IamAuthenticationSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private GoogleOAuthService googleOAuthService;

    @MockitoBean
    private EmailSenderPort emailSenderPort;

    @MockitoBean
    private SmsSenderPort smsSenderPort;

    @Test
    void successfulLoginSetsHttpOnlyCookiesAndOmitsSecretsFromTheBody() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("login-ok");
        IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "BUYER");

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + IamIntegrationSupport.PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(cookie().httpOnly("artcenter_access", true))
                .andExpect(cookie().httpOnly("artcenter_refresh", true))
                .andReturn();

        String body = login.getResponse().getContentAsString();
        assertThat(body).doesNotContain(IamIntegrationSupport.PASSWORD);
        assertThat(body).doesNotContain(login.getResponse().getCookie("artcenter_access").getValue());
        mockMvc.perform(get("/api/v1/auth/me").cookie(login.getResponse().getCookie("artcenter_access")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void unknownEmailAndWrongPasswordReturnTheSameSafeError() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("safe-error");
        IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "BUYER");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + IamIntegrationSupport.uniqueEmail("missing") + "\",\"password\":\""
                                + IamIntegrationSupport.PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("Invalid email or password."));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"WrongPassword123!\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("Invalid email or password."));
    }

    @Test
    void restrictedAccountStatesCannotAuthenticate() throws Exception {
        assertLoginRejected("SUSPENDED", "ACCOUNT_SUSPENDED");
        assertLoginRejected("DEACTIVATED", "ACCOUNT_DEACTIVATED");
        assertLoginRejected("ANONYMIZED", "ACCOUNT_ANONYMIZED");

        String deletedEmail = IamIntegrationSupport.uniqueEmail("deleted");
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + deletedEmail + "\",\"password\":\"" + IamIntegrationSupport.PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void repeatedFailuresBlockEvenACorrectPasswordWithoutRevealingAccountState() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("brute");
        IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "BUYER");

        for (int attempt = 0; attempt < 5; attempt++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"password\":\"WrongPassword123!\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + IamIntegrationSupport.PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(cookie().doesNotExist("artcenter_access"));
    }

    @Test
    void logoutAndRefreshRotationInvalidateThePreviousSession() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("session");
        IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "BUYER");
        MvcResult login = IamIntegrationSupport.login(mockMvc, email, IamIntegrationSupport.PASSWORD);
        Cookie access = login.getResponse().getCookie("artcenter_access");
        Cookie refresh = login.getResponse().getCookie("artcenter_refresh");

        MvcResult refreshed = mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh))
                .andExpect(status().isOk())
                .andReturn();
        Cookie rotatedRefresh = refreshed.getResponse().getCookie("artcenter_refresh");
        assertThat(rotatedRefresh.getValue()).isNotEqualTo(refresh.getValue());
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(refreshed.getResponse().getCookie("artcenter_access"), rotatedRefresh))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/auth/me").cookie(refreshed.getResponse().getCookie("artcenter_access")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me").cookie(access))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void passwordRecoveryHidesUnknownEmailsAndRejectsReuseExpiryAndRateLimits() throws Exception {
        mockMvc.perform(post("/api/v1/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + IamIntegrationSupport.uniqueEmail("unknown-reset") + "\"}"))
                .andExpect(status().isAccepted());

        String email = IamIntegrationSupport.uniqueEmail("reset");
        UserAccount user = IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "BUYER");
        Cookie access = IamIntegrationSupport.loginCookie(mockMvc, email);

        mockMvc.perform(post("/api/v1/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted());
        String token = IamIntegrationSupport.latestResetToken(emailSenderPort, email);

        mockMvc.perform(post("/api/v1/auth/password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\",\"newPassword\":\"NewStrongPass1!\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/auth/me").cookie(access))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\",\"newPassword\":\"AnotherPass1!\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OR_EXPIRED_PASSWORD_RESET_TOKEN"));
        IamIntegrationSupport.login(mockMvc, email, "NewStrongPass1!")
                .getResponse();
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"NewStrongPass1!\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted());
        String expired = IamIntegrationSupport.latestResetToken(emailSenderPort, email);
        IamIntegrationSupport.expirePasswordResetTokens(jdbcTemplate, user.getId());
        mockMvc.perform(post("/api/v1/auth/password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + expired + "\",\"newPassword\":\"ExpiredPass1!\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OR_EXPIRED_PASSWORD_RESET_TOKEN"));

        String limitedEmail = IamIntegrationSupport.uniqueEmail("reset-limit");
        IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, limitedEmail, "BUYER");
        for (int attempt = 0; attempt < 5; attempt++) {
            mockMvc.perform(post("/api/v1/auth/password/forgot")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + limitedEmail + "\"}"))
                    .andExpect(status().isAccepted());
        }
        mockMvc.perform(post("/api/v1/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + limitedEmail + "\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_RATE_LIMITED"));
    }

    @Test
    void googleOnlyAccountCannotPasswordLoginAndStillRequiresPhoneVerification() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("google-only");
        googleOAuthService.complete(new GoogleProfile(
                "google-sub-" + UUID.randomUUID(),
                email,
                true,
                "Abebe",
                "Bikila"
        ));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + IamIntegrationSupport.PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        UserAccount created = userAccountRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(created.getPasswordHash()).isNull();
        assertThat(created.isEmailVerified()).isTrue();
        assertThat(created.isPhoneVerified()).isFalse();
        assertThat(created.getAccountStatus()).isEqualTo("PENDING_VERIFICATION");
    }

    private void assertLoginRejected(String status, String code) throws Exception {
        String email = IamIntegrationSupport.uniqueEmail(status.toLowerCase());
        UserAccount user = IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "BUYER");
        if ("SUSPENDED".equals(status)) {
            user.suspend(UUID.randomUUID(), "Policy review");
        } else if ("DEACTIVATED".equals(status)) {
            user.deactivate();
        } else {
            jdbcTemplate.update(
                    "UPDATE users SET account_status = ?, email = ?, phone_number = NULL WHERE id = ?",
                    status,
                    "anonymized-" + user.getId() + "@deleted.local",
                    user.getId()
            );
        }
        if (!"ANONYMIZED".equals(status)) {
            userAccountRepository.save(user);
        }
        String loginEmail = "ANONYMIZED".equals(status)
                ? "anonymized-" + user.getId() + "@deleted.local"
                : email;
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + loginEmail + "\",\"password\":\"" + IamIntegrationSupport.PASSWORD + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(code));
    }
}
