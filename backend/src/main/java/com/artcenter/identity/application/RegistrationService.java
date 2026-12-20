package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.RegisterRequest;
import com.artcenter.identity.api.UserProfileResponse;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Creates restricted accounts for ART-13. Email and SMS dispatch are added by ART-14 and ART-15.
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

    public RegistrationService(
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository,
            PasswordEncoder passwordEncoder,
            EmailVerificationService emailVerificationService
    ) {
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailVerificationService = emailVerificationService;
    }

    public UserProfileResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String phoneNumber = request.phoneNumber().trim();

        if (userAccountRepository.existsByEmailIgnoreCase(email)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "EMAIL_ALREADY_REGISTERED",
                    "An account with this email address already exists."
            );
        }
        if (userAccountRepository.existsByPhoneNumber(phoneNumber)) {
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

        emailVerificationService.sendVerification(savedAccount);

        return UserProfileResponse.from(savedAccount, Set.of(BUYER_ROLE));
    }
}
