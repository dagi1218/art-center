package com.artcenter.identity.api;

import com.artcenter.common.ports.EmailDeliveryCategory;
import com.artcenter.common.ports.EmailSenderPort;
import com.artcenter.common.ports.SmsSenderPort;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IamContactVerificationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private EmailSenderPort emailSenderPort;

    @MockitoBean
    private SmsSenderPort smsSenderPort;

    @Test
    void emailThenPhoneVerificationActivatesTheAccountAndAllowsLogin() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("verify-email-first");
        String phone = IamIntegrationSupport.uniquePhone();
        IamIntegrationSupport.register(mockMvc, email, phone);

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + IamIntegrationSupport.latestVerificationToken(emailSenderPort, email) + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(true))
                .andExpect(jsonPath("$.phoneVerified").value(false))
                .andExpect(jsonPath("$.accountStatus").value("PENDING_VERIFICATION"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + IamIntegrationSupport.PASSWORD + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_VERIFIED"));

        mockMvc.perform(post("/api/v1/auth/sms/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"" + phone + "\",\"code\":\""
                                + IamIntegrationSupport.latestOtp(smsSenderPort, phone) + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(true))
                .andExpect(jsonPath("$.phoneVerified").value(true))
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"));

        IamIntegrationSupport.loginCookie(mockMvc, email);
    }

    @Test
    void phoneThenEmailVerificationAlsoActivatesTheAccount() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("verify-phone-first");
        String phone = IamIntegrationSupport.uniquePhone();
        IamIntegrationSupport.register(mockMvc, email, phone);

        IamIntegrationSupport.verifyPhone(mockMvc, phone, IamIntegrationSupport.latestOtp(smsSenderPort, phone));
        UserAccount afterPhone = userAccountRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(afterPhone.isPhoneVerified()).isTrue();
        assertThat(afterPhone.getAccountStatus()).isEqualTo("PENDING_VERIFICATION");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + IamIntegrationSupport.PASSWORD + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_VERIFIED"));

        IamIntegrationSupport.verifyEmail(mockMvc, IamIntegrationSupport.latestVerificationToken(emailSenderPort, email));
        IamIntegrationSupport.loginCookie(mockMvc, email);
    }

    @Test
    void invalidReusedAndExpiredEmailTokensAreRejected() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("email-token");
        IamIntegrationSupport.register(mockMvc, email, IamIntegrationSupport.uniquePhone());
        String token = IamIntegrationSupport.latestVerificationToken(emailSenderPort, email);

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"not-a-real-token-value\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OR_EXPIRED_EMAIL_TOKEN"));

        IamIntegrationSupport.verifyEmail(mockMvc, token);
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OR_EXPIRED_EMAIL_TOKEN"));

        String expiredEmail = IamIntegrationSupport.uniqueEmail("email-expired");
        IamIntegrationSupport.register(mockMvc, expiredEmail, IamIntegrationSupport.uniquePhone());
        UserAccount expiredUser = userAccountRepository.findByEmailIgnoreCase(expiredEmail).orElseThrow();
        String expiredToken = IamIntegrationSupport.latestVerificationToken(emailSenderPort, expiredEmail);
        IamIntegrationSupport.expireEmailTokens(jdbcTemplate, expiredUser.getId());

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + expiredToken + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OR_EXPIRED_EMAIL_TOKEN"));
        assertThat(userAccountRepository.findById(expiredUser.getId()).orElseThrow().isEmailVerified()).isFalse();
    }

    @Test
    void emailResendReplacesThePreviousTokenAndHonorsTheHourlyLimit() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("email-resend");
        IamIntegrationSupport.register(mockMvc, email, IamIntegrationSupport.uniquePhone());
        String original = IamIntegrationSupport.latestVerificationToken(emailSenderPort, email);

        mockMvc.perform(post("/api/v1/auth/verify-email/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted());
        String replacement = IamIntegrationSupport.latestVerificationToken(emailSenderPort, email);
        assertThat(replacement).isNotEqualTo(original);

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + original + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OR_EXPIRED_EMAIL_TOKEN"));

        for (int attempt = 0; attempt < 4; attempt++) {
            mockMvc.perform(post("/api/v1/auth/verify-email/resend")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\"}"))
                    .andExpect(status().isAccepted());
        }
        mockMvc.perform(post("/api/v1/auth/verify-email/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("EMAIL_VERIFICATION_RATE_LIMITED"));
    }

    @Test
    void unknownEmailResendDoesNotRevealWhetherTheAccountExists() throws Exception {
        mockMvc.perform(post("/api/v1/auth/verify-email/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + IamIntegrationSupport.uniqueEmail("missing-resend") + "\"}"))
                .andExpect(status().isAccepted());
    }

    @Test
    void emailDeliveryFailureLeavesTheAddressUnverified() throws Exception {
        doThrow(new IllegalStateException("mail down"))
                .when(emailSenderPort)
                .send(anyString(), anyString(), anyString(), eq(EmailDeliveryCategory.VERIFICATION));

        String email = IamIntegrationSupport.uniqueEmail("email-delivery");
        IamIntegrationSupport.register(mockMvc, email, IamIntegrationSupport.uniquePhone());
        assertThat(userAccountRepository.findByEmailIgnoreCase(email).orElseThrow().isEmailVerified()).isFalse();
    }

    @Test
    void invalidExpiredAndLockedSmsCodesAreRejected() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("sms-invalid");
        String phone = IamIntegrationSupport.uniquePhone();
        IamIntegrationSupport.register(mockMvc, email, phone);

        mockMvc.perform(post("/api/v1/auth/sms/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"" + phone + "\",\"code\":\"000000\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OR_EXPIRED_SMS_OTP"));

        for (int attempt = 0; attempt < 4; attempt++) {
            mockMvc.perform(post("/api/v1/auth/sms/verify")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"phoneNumber\":\"" + phone + "\",\"code\":\"000000\"}"))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/v1/auth/sms/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"" + phone + "\",\"code\":\""
                                + IamIntegrationSupport.latestOtp(smsSenderPort, phone) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OR_EXPIRED_SMS_OTP"));
        assertThat(userAccountRepository.findByEmailIgnoreCase(email).orElseThrow().isPhoneVerified()).isFalse();

        String expiredEmail = IamIntegrationSupport.uniqueEmail("sms-expired");
        String expiredPhone = IamIntegrationSupport.uniquePhone();
        IamIntegrationSupport.register(mockMvc, expiredEmail, expiredPhone);
        UserAccount expiredUser = userAccountRepository.findByEmailIgnoreCase(expiredEmail).orElseThrow();
        String expiredOtp = IamIntegrationSupport.latestOtp(smsSenderPort, expiredPhone);
        IamIntegrationSupport.expirePhoneOtps(jdbcTemplate, expiredUser.getId());
        mockMvc.perform(post("/api/v1/auth/sms/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"" + expiredPhone + "\",\"code\":\"" + expiredOtp + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OR_EXPIRED_SMS_OTP"));
    }

    @Test
    void smsSendHidesUnknownPhonesAndHonorsTheHourlyLimit() throws Exception {
        mockMvc.perform(post("/api/v1/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"" + IamIntegrationSupport.uniquePhone() + "\"}"))
                .andExpect(status().isAccepted());

        String email = IamIntegrationSupport.uniqueEmail("sms-limit");
        String phone = IamIntegrationSupport.uniquePhone();
        IamIntegrationSupport.register(mockMvc, email, phone);
        for (int attempt = 0; attempt < 4; attempt++) {
            mockMvc.perform(post("/api/v1/auth/sms/send")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"phoneNumber\":\"" + phone + "\"}"))
                    .andExpect(status().isAccepted());
        }
        mockMvc.perform(post("/api/v1/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"" + phone + "\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("SMS_OTP_RATE_LIMITED"));
    }

    @Test
    void smsDeliveryFailureDoesNotRevealTheFailureOnPublicSend() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("sms-delivery");
        String phone = IamIntegrationSupport.uniquePhone();
        IamIntegrationSupport.register(mockMvc, email, phone);
        doThrow(new IllegalStateException("sms down")).when(smsSenderPort).sendOtp(eq(phone), anyString());

        mockMvc.perform(post("/api/v1/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"" + phone + "\"}"))
                .andExpect(status().isAccepted());
        assertThat(userAccountRepository.findByEmailIgnoreCase(email).orElseThrow().isPhoneVerified()).isFalse();
    }
}
