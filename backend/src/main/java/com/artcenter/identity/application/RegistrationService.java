package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.RegisterRequest;
import com.artcenter.identity.api.UserProfileResponse;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Creates restricted accounts for ART-13 and initiates ART-14/ART-15 verification.
 */
@Service
@Transactional
public class RegistrationService {

    private static final String BUYER_ROLE = "BUYER";
    private static final String ACTIVE_AUTHORIZATION = "ACTIVE";
    private static final String PENDING_VERIFICATION = "PENDING_VERIFICATION";

    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailVerificationService emailVerificationService;
    private final PhoneVerificationService phoneVerificationService;
    private final AttemptRateLimiter rateLimiter;
    private final int registrationMaxPerHour;

    public RegistrationService(
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository,
            PasswordEncoder passwordEncoder,
            EmailVerificationService emailVerificationService,
            PhoneVerificationService phoneVerificationService,
            AttemptRateLimiter rateLimiter,
            @Value("${artcenter.verification.registration-max-per-hour:10}") int registrationMaxPerHour
    ) {
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailVerificationService = emailVerificationService;
        this.phoneVerificationService = phoneVerificationService;
        this.rateLimiter = rateLimiter;
        this.registrationMaxPerHour = registrationMaxPerHour;
    }

    public UserProfileResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String phoneNumber = request.phoneNumber().trim();

        if (!rateLimiter.tryAcquire("register:" + email, registrationMaxPerHour, Duration.ofHours(1))) {
            throw new DomainException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "REGISTRATION_RATE_LIMITED",
                    "Too many registration attempts. Please try again later."
            );
        }

        if (userAccountRepository.existsByEmailIgnoreCase(email)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "EMAIL_ALREADY_REGISTERED",
                    "An account with this email address already exists."
            );
        }
        if (userAccountRepository.existsByPhoneNumberAndPhoneVerifiedTrue(phoneNumber)
                || userAccountRepository.existsByPhoneNumber(phoneNumber)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "PHONE_ALREADY_REGISTERED",
                    "An account with this phone number already exists."
            );
        }

        UserAccount account = new UserAccount(
                UUID.randomUUID(),
                email,
                phoneNumber,
                request.firstName().trim(),
                request.lastName().trim(),
                false,
                false,
                PENDING_VERIFICATION
        );
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        UserAccount savedAccount = userAccountRepository.save(account);

        userRoleRepository.save(new UserRole(
                UUID.randomUUID(),
                savedAccount.getId(),
                BUYER_ROLE,
                ACTIVE_AUTHORIZATION
        ));

        try {
            emailVerificationService.sendVerification(savedAccount);
        } catch (DomainException ignored) {
            // Failed delivery leaves the email unverified and the account pending.
        }
        try {
            phoneVerificationService.sendOtpForUser(savedAccount);
        } catch (DomainException ignored) {
            // Phone stays unverified; SMS can be retried through /auth/sms/send.
        }

        return UserProfileResponse.from(savedAccount, Set.of(BUYER_ROLE));
    }
}
