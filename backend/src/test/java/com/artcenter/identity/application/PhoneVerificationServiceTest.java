package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.SmsSenderPort;
import com.artcenter.identity.api.UserProfileResponse;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.PhoneVerificationOtpRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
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
class PhoneVerificationServiceTest {

    @Autowired
    private PhoneVerificationService phoneVerificationService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private PhoneVerificationOtpRepository otpRepository;

    @MockitoBean
    private SmsSenderPort smsSenderPort;

    @Test
    void correctOtpVerifiesPhoneAndActivatesWhenEmailIsVerified() {
        UserAccount user = createUser(true);
        phoneVerificationService.sendOtpForUser(user);

        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(smsSenderPort).sendOtp(org.mockito.ArgumentMatchers.eq(user.getPhoneNumber()), codeCaptor.capture());

        UserProfileResponse response = phoneVerificationService.verify(user.getPhoneNumber(), codeCaptor.getValue());
        UserAccount saved = userAccountRepository.findById(user.getId()).orElseThrow();
        assertThat(response.phoneVerified()).isTrue();
        assertThat(response.accountStatus()).isEqualTo("ACTIVE");
        assertThat(saved.getPhoneVerifiedAt()).isNotNull();

        assertThatThrownBy(() -> phoneVerificationService.verify(user.getPhoneNumber(), codeCaptor.getValue()))
                .isInstanceOf(DomainException.class)
                .satisfies(exception -> {
                    DomainException domainException = (DomainException) exception;
                    assertThat(domainException.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(domainException.getCode()).isEqualTo("PHONE_ALREADY_VERIFIED");
                });
    }

    @Test
    void publicSendDoesNotRevealUnknownPhonesOrDeliveryFailures() {
        phoneVerificationService.sendOtp("+251900000000");

        UserAccount user = createUser(false);
        doThrow(new IllegalStateException("sms down")).when(smsSenderPort)
                .sendOtp(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());

        phoneVerificationService.sendOtp(user.getPhoneNumber());
        assertThat(userAccountRepository.findById(user.getId()).orElseThrow().isPhoneVerified()).isFalse();
    }

    @Test
    void rejectsIncorrectOtpAndKeepsPhoneUnverified() {
        UserAccount user = createUser(false);
        phoneVerificationService.sendOtpForUser(user);

        assertThatThrownBy(() -> phoneVerificationService.verify(user.getPhoneNumber(), "000000"))
                .isInstanceOf(DomainException.class)
                .hasMessage("The SMS verification code is invalid or has expired.");
        assertThat(userAccountRepository.findById(user.getId()).orElseThrow().isPhoneVerified()).isFalse();
        assertThat(otpRepository.findFirstByPhoneNumberAndUsedAtIsNullOrderByCreatedAtDesc(user.getPhoneNumber()))
                .get()
                .extracting(otp -> otp.getAttemptCount())
                .isEqualTo(1);
    }

    @Test
    void locksOtpAfterMaximumFailedAttempts() {
        UserAccount user = createUser(false);
        phoneVerificationService.sendOtpForUser(user);

        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(smsSenderPort).sendOtp(org.mockito.ArgumentMatchers.eq(user.getPhoneNumber()), codeCaptor.capture());
        String correctCode = codeCaptor.getValue();

        for (int attempt = 0; attempt < 5; attempt++) {
            assertThatThrownBy(() -> phoneVerificationService.verify(user.getPhoneNumber(), "000000"))
                    .isInstanceOf(DomainException.class);
        }

        assertThatThrownBy(() -> phoneVerificationService.verify(user.getPhoneNumber(), correctCode))
                .isInstanceOf(DomainException.class)
                .hasMessage("The SMS verification code is invalid or has expired.");
        assertThat(userAccountRepository.findById(user.getId()).orElseThrow().isPhoneVerified()).isFalse();
    }

    private UserAccount createUser(boolean emailVerified) {
        UUID id = UUID.randomUUID();
        String phoneSuffix = String.format("%08d", Math.floorMod(id.hashCode(), 100_000_000));
        UserAccount user = userAccountRepository.save(new UserAccount(
                id,
                id + "@example.com",
                "+2519" + phoneSuffix,
                "Obssa",
                "Degefu",
                emailVerified,
                false,
                "PENDING_VERIFICATION"
        ));
        userRoleRepository.save(new UserRole(UUID.randomUUID(), id, "BUYER", "ACTIVE"));
        return user;
    }
}
