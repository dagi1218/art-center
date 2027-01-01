package com.artcenter.identity.application;

import com.artcenter.common.ports.EmailDeliveryResult;
import com.artcenter.common.ports.EmailSenderPort;
import com.artcenter.common.ports.SmsSenderPort;
import com.artcenter.identity.api.RegisterRequest;
import com.artcenter.identity.api.UserProfileResponse;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.EmailVerificationTokenRepository;
import com.artcenter.identity.infrastructure.PhoneVerificationOtpRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

/**
 * Verifies real transaction commit behavior when outbound email or SMS delivery fails
 * during registration (cannot be annotated @Transactional, which masks rollback-only errors).
 */
@SpringBootTest
@ActiveProfiles("test")
class RegistrationTransactionTest {

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private EmailVerificationTokenRepository emailVerificationTokenRepository;

    @Autowired
    private PhoneVerificationOtpRepository phoneVerificationOtpRepository;

    @MockitoBean
    private EmailSenderPort emailSenderPort;

    @MockitoBean
    private SmsSenderPort smsSenderPort;

    private UUID createdUserId;

    @AfterEach
    void tearDown() {
        if (createdUserId != null) {
            emailVerificationTokenRepository.deleteAll(
                    emailVerificationTokenRepository.findAllByUserIdAndUsedAtIsNull(createdUserId)
            );
            phoneVerificationOtpRepository.deleteAll(
                    phoneVerificationOtpRepository.findAllByUserIdAndUsedAtIsNull(createdUserId)
            );
            userRoleRepository.deleteAll(
                    userRoleRepository.findAllByUserIdAndAuthorizationState(createdUserId, "ACTIVE")
            );
            userAccountRepository.deleteById(createdUserId);
            createdUserId = null;
        }
    }

    @Test
    void commitsPendingAccountWhenSmsAndEmailDeliveryBothFail() {
        doCallRealMethod().when(emailSenderPort).send(
                anyString(),
                anyString(),
                anyString(),
                any(com.artcenter.common.ports.EmailDeliveryCategory.class)
        );
        when(emailSenderPort.deliver(any())).thenReturn(
                EmailDeliveryResult.failure("smtp", "SMTP_DELIVERY_FAILED", "SMTP unavailable.")
        );
        doThrow(new IllegalStateException("SMS gateway down"))
                .when(smsSenderPort).sendOtp(anyString(), anyString());

        String uniqueSuffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "tx-test-" + uniqueSuffix + "@example.com";
        String phone = "+2519" + String.format("%08d", Math.floorMod(uniqueSuffix.hashCode(), 100_000_000));

        UserProfileResponse response = registrationService.register(new RegisterRequest(
                "Tx", "Tester", email, phone, "StrongPassword123!"
        ));
        createdUserId = response.id();

        UserAccount persisted = userAccountRepository.findById(createdUserId).orElseThrow();
        assertThat(persisted.getAccountStatus()).isEqualTo("PENDING_VERIFICATION");
        assertThat(persisted.isEmailVerified()).isFalse();
        assertThat(persisted.isPhoneVerified()).isFalse();
        assertThat(emailVerificationTokenRepository.findAllByUserIdAndUsedAtIsNull(createdUserId)).isEmpty();
        assertThat(phoneVerificationOtpRepository.findAllByUserIdAndUsedAtIsNull(createdUserId)).isEmpty();
    }
}
