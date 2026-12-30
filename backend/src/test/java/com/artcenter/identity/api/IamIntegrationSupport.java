package com.artcenter.identity.api;

import com.artcenter.common.ports.EmailDeliveryCategory;
import com.artcenter.common.ports.EmailSenderPort;
import com.artcenter.common.ports.SmsSenderPort;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import jakarta.servlet.http.Cookie;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Shared HTTP helpers for ART-24 IAM integration tests.
 */
final class IamIntegrationSupport {

    static final String PASSWORD = "StrongPassword123!";
    private static final AtomicInteger PHONE_SEQUENCE = new AtomicInteger(10_000_000);

    private IamIntegrationSupport() {
    }

    static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.com";
    }

    static String uniquePhone() {
        return "+2519" + String.format("%08d", PHONE_SEQUENCE.getAndIncrement());
    }

    static String registerJson(String email, String phone) {
        return """
                {
                  "firstName": "Abebe",
                  "lastName": "Bikila",
                  "email": "%s",
                  "phoneNumber": "%s",
                  "password": "%s"
                }
                """.formatted(email, phone, PASSWORD);
    }

    static MvcResult register(MockMvc mockMvc, String email, String phone) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(email, phone)))
                .andExpect(status().isCreated())
                .andReturn();
    }

    static MvcResult login(MockMvc mockMvc, String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andReturn();
    }

    static Cookie loginCookie(MockMvc mockMvc, String email) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return login.getResponse().getCookie("artcenter_access");
    }

    static String latestVerificationToken(EmailSenderPort emailSenderPort, String email) {
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailSenderPort, atLeastOnce()).send(
                eq(email),
                anyString(),
                body.capture(),
                eq(EmailDeliveryCategory.VERIFICATION)
        );
        List<String> bodies = body.getAllValues();
        return bodies.get(bodies.size() - 1).replaceAll("(?s).*token=([^\\s]+).*", "$1");
    }

    static String latestOtp(SmsSenderPort smsSenderPort, String phone) {
        ArgumentCaptor<String> otp = ArgumentCaptor.forClass(String.class);
        verify(smsSenderPort, atLeastOnce()).sendOtp(eq(phone), otp.capture());
        List<String> codes = otp.getAllValues();
        return codes.get(codes.size() - 1);
    }

    static String latestResetToken(EmailSenderPort emailSenderPort, String email) {
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailSenderPort, atLeastOnce()).send(
                eq(email),
                anyString(),
                body.capture(),
                eq(EmailDeliveryCategory.PASSWORD_RESET)
        );
        List<String> bodies = body.getAllValues();
        return bodies.get(bodies.size() - 1).replaceAll("(?s).*token=([^\\s]+).*", "$1");
    }

    static void verifyEmail(MockMvc mockMvc, String token) throws Exception {
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\"}"))
                .andExpect(status().isOk());
    }

    static void verifyPhone(MockMvc mockMvc, String phone, String otp) throws Exception {
        mockMvc.perform(post("/api/v1/auth/sms/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"" + phone + "\",\"code\":\"" + otp + "\"}"))
                .andExpect(status().isOk());
    }

    static UserAccount createActiveUser(
            UserAccountRepository users,
            UserRoleRepository roles,
            PasswordEncoder passwordEncoder,
            String email,
            String role
    ) {
        UUID id = UUID.randomUUID();
        UserAccount user = new UserAccount(
                id,
                email,
                uniquePhone(),
                "Abebe",
                "Bikila",
                true,
                true,
                "ACTIVE"
        );
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        users.save(user);
        roles.save(new UserRole(UUID.randomUUID(), id, role, "ACTIVE"));
        if (!"BUYER".equals(role)) {
            roles.save(new UserRole(UUID.randomUUID(), id, "BUYER", "ACTIVE"));
        }
        return user;
    }

    static void expireEmailTokens(JdbcTemplate jdbc, UUID userId) {
        jdbc.update(
                "UPDATE email_verification_tokens SET expires_at = ? WHERE user_id = ?",
                Timestamp.from(Instant.now().minusSeconds(30)),
                userId
        );
    }

    static void expirePhoneOtps(JdbcTemplate jdbc, UUID userId) {
        jdbc.update(
                "UPDATE phone_verification_otps SET expires_at = ? WHERE user_id = ?",
                Timestamp.from(Instant.now().minusSeconds(30)),
                userId
        );
    }

    static void expirePasswordResetTokens(JdbcTemplate jdbc, UUID userId) {
        jdbc.update(
                "UPDATE password_reset_tokens SET expires_at = ? WHERE user_id = ?",
                Timestamp.from(Instant.now().minusSeconds(30)),
                userId
        );
    }
}
