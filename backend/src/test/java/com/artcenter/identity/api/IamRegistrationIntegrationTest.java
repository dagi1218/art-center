package com.artcenter.identity.api;

import com.artcenter.common.ports.EmailSenderPort;
import com.artcenter.common.ports.SmsSenderPort;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IamRegistrationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @MockitoBean
    private EmailSenderPort emailSenderPort;

    @MockitoBean
    private SmsSenderPort smsSenderPort;

    @Test
    void registrationCreatesAPendingBuyerWithoutIssuingASession() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("reg");
        String phone = IamIntegrationSupport.uniquePhone();

        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(IamIntegrationSupport.registerJson(email, phone)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.phoneNumber").value(phone))
                .andExpect(jsonPath("$.emailVerified").value(false))
                .andExpect(jsonPath("$.phoneVerified").value(false))
                .andExpect(jsonPath("$.accountStatus").value("PENDING_VERIFICATION"))
                .andExpect(jsonPath("$.roles[0]").value("BUYER"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(cookie().doesNotExist("artcenter_access"))
                .andExpect(cookie().doesNotExist("artcenter_refresh"))
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain(IamIntegrationSupport.PASSWORD);
        UserAccount stored = userAccountRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(stored.getPasswordHash()).isNotBlank();
        assertThat(stored.getPasswordHash()).doesNotContain(IamIntegrationSupport.PASSWORD);
        assertThat(userRoleRepository.findAllByUserIdAndAuthorizationState(stored.getId(), "ACTIVE"))
                .extracting(role -> role.getRoleType())
                .containsExactly("BUYER");
    }

    @Test
    void duplicateEmailIsRejectedIgnoringCase() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("dup-email");
        IamIntegrationSupport.register(mockMvc, email, IamIntegrationSupport.uniquePhone());

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(IamIntegrationSupport.registerJson(email.toUpperCase(), IamIntegrationSupport.uniquePhone())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
        assertThat(userAccountRepository.findAll().stream().filter(user -> email.equalsIgnoreCase(user.getEmail())).count())
                .isEqualTo(1);
    }

    @Test
    void duplicateUnverifiedPhoneIsRejected() throws Exception {
        String phone = IamIntegrationSupport.uniquePhone();
        IamIntegrationSupport.register(mockMvc, IamIntegrationSupport.uniqueEmail("dup-phone-a"), phone);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(IamIntegrationSupport.registerJson(IamIntegrationSupport.uniqueEmail("dup-phone-b"), phone)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PHONE_ALREADY_REGISTERED"));
    }

    @Test
    void duplicateVerifiedPhoneIsRejected() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("verified-phone");
        String phone = IamIntegrationSupport.uniquePhone();
        IamIntegrationSupport.register(mockMvc, email, phone);
        IamIntegrationSupport.verifyEmail(mockMvc, IamIntegrationSupport.latestVerificationToken(emailSenderPort, email));
        IamIntegrationSupport.verifyPhone(mockMvc, phone, IamIntegrationSupport.latestOtp(smsSenderPort, phone));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(IamIntegrationSupport.registerJson(IamIntegrationSupport.uniqueEmail("verified-phone-2"), phone)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PHONE_ALREADY_REGISTERED"));
    }

    @Test
    void invalidRegistrationPayloadIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "firstName": "",
                                  "lastName": "Bikila",
                                  "email": "not-an-email",
                                  "phoneNumber": "0911234567",
                                  "password": "short"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void pendingAccountCannotAuthenticate() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("pending-login");
        IamIntegrationSupport.register(mockMvc, email, IamIntegrationSupport.uniquePhone());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + IamIntegrationSupport.PASSWORD + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_VERIFIED"))
                .andExpect(cookie().doesNotExist("artcenter_access"));
    }

    @Test
    void registrationAttemptsAreRateLimitedPerEmail() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("reg-limit");
        IamIntegrationSupport.register(mockMvc, email, IamIntegrationSupport.uniquePhone());

        for (int attempt = 0; attempt < 49; attempt++) {
            mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(IamIntegrationSupport.registerJson(email, IamIntegrationSupport.uniquePhone())))
                    .andExpect(status().isConflict());
        }

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(IamIntegrationSupport.registerJson(email, IamIntegrationSupport.uniquePhone())))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("REGISTRATION_RATE_LIMITED"));
    }

    @Test
    void deliveryFailureStillCreatesAPendingAccount() throws Exception {
        org.mockito.Mockito.doThrow(new IllegalStateException("mail down"))
                .when(emailSenderPort)
                .send(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.eq(
                                com.artcenter.common.ports.EmailDeliveryCategory.VERIFICATION));
        org.mockito.Mockito.doThrow(new IllegalStateException("sms down"))
                .when(smsSenderPort)
                .sendOtp(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());

        String email = IamIntegrationSupport.uniqueEmail("delivery-fail");
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(IamIntegrationSupport.registerJson(email, IamIntegrationSupport.uniquePhone())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountStatus").value("PENDING_VERIFICATION"))
                .andExpect(jsonPath("$.emailVerified").value(false))
                .andExpect(jsonPath("$.phoneVerified").value(false));
    }
}
