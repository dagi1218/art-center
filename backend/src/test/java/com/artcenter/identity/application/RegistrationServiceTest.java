package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.EmailSenderPort;
import com.artcenter.common.ports.SmsSenderPort;
import com.artcenter.identity.api.RegisterRequest;
import com.artcenter.identity.api.UserProfileResponse;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RegistrationServiceTest {

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private EmailSenderPort emailSenderPort;

    @MockitoBean
    private SmsSenderPort smsSenderPort;

    @Test
    void createsPendingBuyerWithEncodedPassword() {
        UserProfileResponse response = registrationService.register(new RegisterRequest(
                "Abiy", "Asebelign", "AbiyeAsebelign@gmail.com", "+251912345678", "SupaPassword123!"
        ));

        UserAccount saved = userAccountRepository.findById(response.id()).orElseThrow();
        assertThat(response.email()).isEqualTo("abiyeasebelign@gmail.com");
        assertThat(response.accountStatus()).isEqualTo("PENDING_VERIFICATION");
        assertThat(response.emailVerified()).isFalse();
        assertThat(response.phoneVerified()).isFalse();
        assertThat(response.roles()).containsExactly("BUYER");
        assertThat(passwordEncoder.matches("SupaPassword123!", saved.getPasswordHash())).isTrue();
        assertThat(userRoleRepository.findAllByUserIdAndAuthorizationState(saved.getId(), "ACTIVE"))
                .extracting(role -> role.getRoleType())
                .containsExactly("BUYER");
    }

    @Test
    void failedEmailDeliveryStillCreatesUnverifiedAccount() {
        doThrow(new IllegalStateException("smtp down")).when(emailSenderPort).send(anyString(), anyString(), anyString());

        UserProfileResponse response = registrationService.register(new RegisterRequest(
                "Obssa", "Degefu", "Obssa@example.com", "+251911111111", "SupaPassword123!"
        ));

        UserAccount saved = userAccountRepository.findById(response.id()).orElseThrow();
        assertThat(saved.isEmailVerified()).isFalse();
        assertThat(saved.isPhoneVerified()).isFalse();
        assertThat(saved.getAccountStatus()).isEqualTo("PENDING_VERIFICATION");
    }

    @Test
    void rejectsDuplicateEmailIgnoringCase() {
        registrationService.register(new RegisterRequest(
                "Biruk", "Asebelign", "ABiyeAsEbelign@gmail.com", "+251912345678", "SupaPassword123!"
        ));

        assertThatThrownBy(() -> registrationService.register(new RegisterRequest(
                "Abiy", "Asebelign", "abiyeasebelign@gmail.com", "+251912345679", "AnotherPassword123!"
        )))
                .isInstanceOf(DomainException.class)
                .satisfies(exception -> {
                    DomainException domainException = (DomainException) exception;
                    assertThat(domainException.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(domainException.getCode()).isEqualTo("EMAIL_ALREADY_REGISTERED");
                });
    }

    @Test
    void rejectsDuplicatePhoneNumber() {
        registrationService.register(new RegisterRequest(
                "Abiy", "Asebelign", "abiyeasebelign@gmail.com", "+251912345678", "SupaPassword123!"
        ));

        assertThatThrownBy(() -> registrationService.register(new RegisterRequest(
                "Biruk", "Asebelign", "birukeAsebelign@gmail.com", "+251912345678", "AnotherSupaPassword123!"
        )))
                .isInstanceOf(DomainException.class)
                .satisfies(exception -> {
                    DomainException domainException = (DomainException) exception;
                    assertThat(domainException.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(domainException.getCode()).isEqualTo("PHONE_ALREADY_REGISTERED");
                });
    }
}
