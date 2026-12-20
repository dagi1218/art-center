package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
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
                bodyCaptor.capture()
        );
        String rawToken = bodyCaptor.getValue().replaceAll("(?s).*token=([^\\s]+).*", "$1");

        UserProfileResponse response = emailVerificationService.verify(rawToken);
        assertThat(response.emailVerified()).isTrue();
        assertThat(response.phoneVerified()).isFalse();
        assertThat(response.accountStatus()).isEqualTo("PENDING_VERIFICATION");

        assertThatThrownBy(() -> emailVerificationService.verify(rawToken))
                .isInstanceOf(DomainException.class)
                .hasMessage("The email verification token is invalid or has expired.");
    }

    @Test
    void rejectsUnknownToken() {
        assertThatThrownBy(() -> emailVerificationService.verify("this-token-does-not-exist"))
                .isInstanceOf(DomainException.class)
                .hasMessage("The email verification token is invalid or has expired.");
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
