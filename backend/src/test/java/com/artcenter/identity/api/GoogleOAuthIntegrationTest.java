package com.artcenter.identity.api;

import com.artcenter.common.ports.SmsSenderPort;
import com.artcenter.identity.application.GoogleOAuthResult;
import com.artcenter.identity.application.GoogleOAuthService;
import com.artcenter.identity.application.GoogleProfile;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.OAuthIdentityRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import jakarta.servlet.http.Cookie;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GoogleOAuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private GoogleOAuthService googleOAuthService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private OAuthIdentityRepository oauthIdentityRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private SmsSenderPort smsSenderPort;

    @Test
    void googleAuthorizationStartsAtTheProvider() throws Exception {
        mockMvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("https://accounts.google.com/**"));
    }

    @Test
    void invalidGoogleCallbackDoesNotEstablishASession() throws Exception {
        MvcResult result = mockMvc.perform(get("/login/oauth2/code/google")
                        .param("error", "access_denied"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "http://localhost:3000/login?oauth=error"))
                .andReturn();

        assertNoUsableSessionCookie(result.getResponse().getCookie("artcenter_access"));
        assertNoUsableSessionCookie(result.getResponse().getCookie("artcenter_refresh"));
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void newGoogleAccountStaysPendingUntilPhoneVerification() throws Exception {
        String email = "google-new-" + UUID.randomUUID() + "@example.com";
        String subject = "google-sub-" + UUID.randomUUID();

        GoogleOAuthResult result = googleOAuthService.complete(new GoogleProfile(
                subject, email, true, "Abebe", "Bikila"
        ));

        assertThat(result.outcome()).isEqualTo(GoogleOAuthResult.Outcome.PHONE_VERIFICATION_REQUIRED);
        assertThat(result.session()).isNull();
        assertThat(result.phoneTicket()).isNotBlank();

        UserAccount created = userAccountRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(created.isEmailVerified()).isTrue();
        assertThat(created.isPhoneVerified()).isFalse();
        assertThat(created.getAccountStatus()).isEqualTo("PENDING_VERIFICATION");
        assertThat(created.getPasswordHash()).isNull();
        assertThat(oauthIdentityRepository.findByProviderAndProviderSubject("GOOGLE", subject)).isPresent();
        assertThat(userAccountRepository.findAll().stream().filter(user -> email.equals(user.getEmail())).count())
                .isEqualTo(1);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isUnauthorized());

        String phone = "+2519" + String.format("%08d", Math.floorMod(created.getId().hashCode(), 100_000_000));
        mockMvc.perform(post("/api/v1/auth/oauth/phone")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticket\":\"" + result.phoneTicket() + "\",\"phoneNumber\":\"" + phone + "\"}"))
                .andExpect(status().isAccepted());

        ArgumentCaptor<String> otp = ArgumentCaptor.forClass(String.class);
        verify(smsSenderPort).sendOtp(eq(phone), otp.capture());

        mockMvc.perform(post("/api/v1/auth/sms/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"" + phone + "\",\"code\":\"" + otp.getValue() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.phoneVerified").value(true));

        GoogleOAuthResult afterVerification = googleOAuthService.complete(new GoogleProfile(
                subject, email, true, "Abebe", "Bikila"
        ));
        assertThat(afterVerification.outcome()).isEqualTo(GoogleOAuthResult.Outcome.SESSION);
        assertThat(afterVerification.session().accessToken()).isNotBlank();
        assertThat(userAccountRepository.findAll().stream().filter(user -> email.equals(user.getEmail())).count())
                .isEqualTo(1);
    }

    @Test
    void existingVerifiedAccountIsLinkedWithoutCreatingADuplicate() {
        UserAccount existing = createActivePasswordUser("google-link-" + UUID.randomUUID() + "@example.com");
        String subject = "google-sub-" + UUID.randomUUID();

        GoogleOAuthResult result = googleOAuthService.complete(new GoogleProfile(
                subject, existing.getEmail(), true, "Abebe", "Bikila"
        ));

        assertThat(result.outcome()).isEqualTo(GoogleOAuthResult.Outcome.SESSION);
        assertThat(result.userId()).isEqualTo(existing.getId());
        assertThat(userAccountRepository.findByEmailIgnoreCase(existing.getEmail())).isPresent();
        assertThat(userAccountRepository.findAll().stream()
                .filter(user -> existing.getEmail().equals(user.getEmail()))
                .count()).isEqualTo(1);
        assertThat(oauthIdentityRepository.findByUserIdAndProvider(existing.getId(), "GOOGLE")).isPresent();
        assertThat(userAccountRepository.findById(existing.getId()).orElseThrow().getPasswordHash()).isNotBlank();
    }

    @Test
    void unverifiedOrInvalidGoogleResponsesAreRejected() {
        GoogleOAuthResult missingEmail = googleOAuthService.complete(new GoogleProfile(
                "sub-1", null, true, "Abebe", "Bikila"
        ));
        GoogleOAuthResult unverified = googleOAuthService.complete(new GoogleProfile(
                "sub-2", "unverified-" + UUID.randomUUID() + "@example.com", false, "Abebe", "Bikila"
        ));

        assertThat(missingEmail.outcome()).isEqualTo(GoogleOAuthResult.Outcome.REJECTED);
        assertThat(unverified.outcome()).isEqualTo(GoogleOAuthResult.Outcome.REJECTED);
        assertThat(missingEmail.session()).isNull();
        assertThat(unverified.session()).isNull();
    }

    @Test
    void suspendedAccountCannotSignInWithGoogle() {
        UserAccount existing = createActivePasswordUser("google-suspended-" + UUID.randomUUID() + "@example.com");
        existing.suspend(UUID.randomUUID(), "Policy review");
        userAccountRepository.save(existing);

        GoogleOAuthResult result = googleOAuthService.complete(new GoogleProfile(
                "google-sub-" + UUID.randomUUID(), existing.getEmail(), true, "Abebe", "Bikila"
        ));

        assertThat(result.outcome()).isEqualTo(GoogleOAuthResult.Outcome.REJECTED);
        assertThat(result.session()).isNull();
        assertThat(result.failureCode()).isEqualTo("ACCOUNT_SUSPENDED");
        assertThat(oauthIdentityRepository.findByUserIdAndProvider(existing.getId(), "GOOGLE")).isEmpty();
    }

    @Test
    void passwordLoginStillWorksForALinkedVerifiedAccount() throws Exception {
        UserAccount existing = createActivePasswordUser("google-password-" + UUID.randomUUID() + "@example.com");
        googleOAuthService.complete(new GoogleProfile(
                "google-sub-" + UUID.randomUUID(), existing.getEmail(), true, "Abebe", "Bikila"
        ));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + existing.getEmail() + "\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isOk())
                .andExpect(cookie().httpOnly("artcenter_access", true));
    }

    @Test
    void invalidPhoneTicketIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/auth/oauth/phone")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticket\":\"not-a-valid-ticket-value\",\"phoneNumber\":\"+251911223344\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OAUTH_TICKET_INVALID"));
    }

    private void assertNoUsableSessionCookie(Cookie cookie) {
        if (cookie != null) {
            assertThat(cookie.getValue()).isNullOrEmpty();
            assertThat(cookie.getMaxAge()).isLessThanOrEqualTo(0);
        }
    }

    private UserAccount createActivePasswordUser(String email) {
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
        user.setPasswordHash(passwordEncoder.encode("StrongPassword123!"));
        userAccountRepository.save(user);
        userRoleRepository.save(new UserRole(UUID.randomUUID(), id, "BUYER", "ACTIVE"));
        return user;
    }
}
