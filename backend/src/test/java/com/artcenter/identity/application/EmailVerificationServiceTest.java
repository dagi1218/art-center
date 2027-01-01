package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.EmailDeliveryCategory;
import com.artcenter.common.ports.EmailDeliveryResult;
import com.artcenter.common.ports.EmailSenderPort;
import com.artcenter.identity.api.UserProfileResponse;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class EmailVerificationServiceTest {

    @Autowired
    private EmailVerificationService emailVerificationService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @MockitoBean
    private EmailSenderPort emailSenderPort;

    @Test
    void sentTokenVerifiesEmailOnlyOnce() {
        UserAccount user = createPendingUser();
        emailVerificationService.sendVerification(user);

        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSenderPort).send(
                org.mockito.ArgumentMatchers.eq(user.getEmail()),
                org.mockito.ArgumentMatchers.anyString(),
                bodyCaptor.capture(),
                org.mockito.ArgumentMatchers.eq(EmailDeliveryCategory.VERIFICATION)
        );
        String rawToken = bodyCaptor.getValue().replaceAll("(?s).*token=([^\\s]+).*", "$1");

        UserProfileResponse response = emailVerificationService.verify(rawToken);
        UserAccount verified = userAccountRepository.findById(user.getId()).orElseThrow();
        assertThat(response.emailVerified()).isTrue();
        assertThat(response.phoneVerified()).isFalse();
        assertThat(response.accountStatus()).isEqualTo("PENDING_VERIFICATION");
        assertThat(verified.getEmailVerifiedAt()).isNotNull();

        assertThatThrownBy(() -> emailVerificationService.verify(rawToken))
                .isInstanceOf(DomainException.class)
                .hasMessage("The email verification token is invalid or has expired.");
    }

    @Test
    void resendReplacesThePreviousTokenAndRejectsIt() {
        UserAccount user = createPendingUser();
        emailVerificationService.sendVerification(user);
        emailVerificationService.resend(user.getEmail());

        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSenderPort, org.mockito.Mockito.times(2)).send(
                org.mockito.ArgumentMatchers.eq(user.getEmail()),
                org.mockito.ArgumentMatchers.anyString(),
                bodyCaptor.capture(),
                org.mockito.ArgumentMatchers.eq(EmailDeliveryCategory.VERIFICATION)
        );
        String firstToken = extractToken(bodyCaptor.getAllValues().get(0));
        String secondToken = extractToken(bodyCaptor.getAllValues().get(1));

        assertThatThrownBy(() -> emailVerificationService.verify(firstToken))
                .isInstanceOf(DomainException.class);
        UserProfileResponse response = emailVerificationService.verify(secondToken);
        assertThat(response.emailVerified()).isTrue();
    }

    @Test
    void failedDeliveryLeavesEmailUnverified() {
        UserAccount user = createPendingUser();

        doThrow(new IllegalStateException("smtp down"))
                .when(emailSenderPort)
                .send(
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.eq(EmailDeliveryCategory.VERIFICATION)
                );

        assertThatThrownBy(() -> emailVerificationService.sendVerification(user))
                .isInstanceOf(DomainException.class)
                .satisfies(exception -> {
                        DomainException domainException = (DomainException) exception;
                        assertThat(domainException.getCode())
                                .isEqualTo("EMAIL_DELIVERY_FAILED");
                });

        assertThat(userAccountRepository.findById(user.getId())
                .orElseThrow()
                .isEmailVerified()).isFalse();
    }

    @Test
    void defaultSendThrowsWhenDeliverReturnsFailureResult() {
        EmailSenderPort failingPort = message ->
                EmailDeliveryResult.failure("smtp", "SMTP_DELIVERY_FAILED", "SMTP provider unavailable.");

        assertThatThrownBy(() -> failingPort.send("user@example.com", "Verify", "Body"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("SMTP provider unavailable.");
    }

    @Test
    void rejectsUnknownToken() {
        assertThatThrownBy(() -> emailVerificationService.verify("this-token-does-not-exist"))
                .isInstanceOf(DomainException.class)
                .hasMessage("The email verification token is invalid or has expired.");
    }

    private String extractToken(String body) {
        return body.replaceAll("(?s).*token=([^\\s]+).*", "$1");
    }

    private UserAccount createPendingUser() {
        UUID id = UUID.randomUUID();
        UserAccount user = userAccountRepository.save(new UserAccount(
                id,
                "Ob22adegefu123@gmail.com",
                "+251977047837",
                "Obssa",
                "Degefu",
                false,
                false,
                "PENDING_VERIFICATION"
        ));
        userRoleRepository.save(new UserRole(UUID.randomUUID(), id, "BUYER", "ACTIVE"));
        return user;
    }
}
