package com.artcenter.identity.application;

import com.artcenter.admin.domain.AuditLogEntry;
import com.artcenter.admin.infrastructure.AuditLogRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.EmailDeliveryCategory;
import com.artcenter.common.ports.EmailSenderPort;
import com.artcenter.identity.domain.PasswordResetToken;
import com.artcenter.identity.domain.RefreshToken;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.PasswordResetTokenRepository;
import com.artcenter.identity.infrastructure.RefreshTokenRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PasswordRecoveryServiceTest {

    @Autowired
    private PasswordRecoveryService passwordRecoveryService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private EmailSenderPort emailSenderPort;

    @Test
    void unknownEmailDoesNotSendMailOrRevealTheAccount() {
        passwordRecoveryService.requestReset("missing-" + UUID.randomUUID() + "@example.com");

        verify(emailSenderPort, never()).send(anyString(), anyString(), anyString(), eq(EmailDeliveryCategory.PASSWORD_RESET));
    }

    @Test
    void resetUpdatesPasswordRevokesSessionsAndRejectsTokenReuse() {
        UserAccount user = createActiveUser("reset-" + UUID.randomUUID() + "@example.com");
        RefreshToken session = refreshTokenRepository.save(new RefreshToken(
                UUID.randomUUID(),
                user.getId(),
                "session-hash-" + user.getId(),
                Instant.now().plusSeconds(3600)
        ));

        passwordRecoveryService.requestReset(user.getEmail());
        String rawToken = capturedToken();

        passwordRecoveryService.resetPassword(rawToken, "NewStrongPass1!");

        UserAccount updated = userAccountRepository.findById(user.getId()).orElseThrow();
        assertThat(passwordEncoder.matches("NewStrongPass1!", updated.getPasswordHash())).isTrue();
        assertThat(passwordEncoder.matches("StrongPassword123!", updated.getPasswordHash())).isFalse();
        assertThat(refreshTokenRepository.findById(session.getId()).orElseThrow().isUsable()).isFalse();

        List<AuditLogEntry> audits = auditLogRepository.findAllByTargetTypeAndTargetId("USER", user.getId().toString());
        assertThat(audits).extracting(AuditLogEntry::getAction).contains("PASSWORD_RESET");

        assertThatThrownBy(() -> passwordRecoveryService.resetPassword(rawToken, "AnotherStrong1!"))
                .isInstanceOf(DomainException.class)
                .hasMessage("The password reset token is invalid or has expired.");
    }

    @Test
    void expiredTokenIsRejected() {
        UserAccount user = createActiveUser("expired-" + UUID.randomUUID() + "@example.com");
        String rawToken = "expired-reset-token-" + user.getId();
        passwordResetTokenRepository.save(new PasswordResetToken(
                UUID.randomUUID(),
                user.getId(),
                TokenHashes.sha256(rawToken),
                Instant.now().minusSeconds(5)
        ));

        assertThatThrownBy(() -> passwordRecoveryService.resetPassword(rawToken, "NewStrongPass1!"))
                .isInstanceOf(DomainException.class)
                .hasMessage("The password reset token is invalid or has expired.");
        assertThat(passwordEncoder.matches("StrongPassword123!", userAccountRepository.findById(user.getId()).orElseThrow().getPasswordHash()))
                .isTrue();
    }

    @Test
    void deliveryFailureStillLooksLikeASuccessfulRequest() {
        UserAccount user = createActiveUser("mailfail-" + UUID.randomUUID() + "@example.com");
        doThrow(new IllegalStateException("smtp down"))
                .when(emailSenderPort)
                .send(anyString(), anyString(), anyString(), eq(EmailDeliveryCategory.PASSWORD_RESET));

        passwordRecoveryService.requestReset(user.getEmail());

        assertThat(passwordResetTokenRepository.findAllByUserIdAndUsedAtIsNull(user.getId())).hasSize(1);
    }

    @Test
    void requestingAgainInvalidatesThePreviousToken() {
        UserAccount user = createActiveUser("resend-" + UUID.randomUUID() + "@example.com");
        passwordRecoveryService.requestReset(user.getEmail());
        passwordRecoveryService.requestReset(user.getEmail());

        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSenderPort, org.mockito.Mockito.times(2)).send(
                eq(user.getEmail()),
                anyString(),
                bodyCaptor.capture(),
                eq(EmailDeliveryCategory.PASSWORD_RESET)
        );
        String firstToken = extractToken(bodyCaptor.getAllValues().get(0));
        String secondToken = extractToken(bodyCaptor.getAllValues().get(1));

        assertThatThrownBy(() -> passwordRecoveryService.resetPassword(firstToken, "NewStrongPass1!"))
                .isInstanceOf(DomainException.class);
        passwordRecoveryService.resetPassword(secondToken, "NewStrongPass1!");
        assertThat(passwordEncoder.matches(
                "NewStrongPass1!",
                userAccountRepository.findById(user.getId()).orElseThrow().getPasswordHash()
        )).isTrue();
    }

    private String capturedToken() {
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSenderPort).send(
                anyString(),
                anyString(),
                bodyCaptor.capture(),
                eq(EmailDeliveryCategory.PASSWORD_RESET)
        );
        return extractToken(bodyCaptor.getValue());
    }

    private String extractToken(String body) {
        return body.replaceAll("(?s).*token=([^\\s]+).*", "$1");
    }

    private UserAccount createActiveUser(String email) {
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
