package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.domain.OAuthIdentity;
import com.artcenter.identity.domain.OAuthPhoneTicket;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.OAuthIdentityRepository;
import com.artcenter.identity.infrastructure.OAuthPhoneTicketRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

/**
 * Validates Google identity claims, then links or creates one ArtCenter account
 * without issuing a session before mandatory verification is complete (ART-23).
 */
@Service
public class GoogleOAuthService {

    static final String PROVIDER = "GOOGLE";
    private static final Duration TICKET_TTL = Duration.ofMinutes(15);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;
    private final OAuthIdentityRepository oauthIdentityRepository;
    private final OAuthPhoneTicketRepository phoneTicketRepository;
    private final AuthenticationService authenticationService;
    private final PhoneVerificationService phoneVerificationService;
    private final AuditTrailPort auditTrailPort;

    public GoogleOAuthService(
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository,
            OAuthIdentityRepository oauthIdentityRepository,
            OAuthPhoneTicketRepository phoneTicketRepository,
            AuthenticationService authenticationService,
            PhoneVerificationService phoneVerificationService,
            AuditTrailPort auditTrailPort
    ) {
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.oauthIdentityRepository = oauthIdentityRepository;
        this.phoneTicketRepository = phoneTicketRepository;
        this.authenticationService = authenticationService;
        this.phoneVerificationService = phoneVerificationService;
        this.auditTrailPort = auditTrailPort;
    }

    @Transactional
    public GoogleOAuthResult complete(GoogleProfile profile) {
        try {
            GoogleProfile validated = validate(profile);
            UserAccount user = resolveAccount(validated);
            rejectIfRestricted(user);
            if (!user.isEmailVerified()) {
                user.markEmailVerified();
            }
            if (isPermitted(user)) {
                AuthenticationService.LoginResult session = authenticationService.establishSession(user);
                auditTrailPort.record(
                        user.getId(),
                        "OAUTH_LOGIN_SUCCEEDED",
                        "USER",
                        user.getId().toString(),
                        null,
                        user.getAccountStatus(),
                        "Google sign-in issued a session"
                );
                return GoogleOAuthResult.session(user.getId(), session);
            }
            String ticket = issuePhoneTicket(user);
            auditTrailPort.record(
                    user.getId(),
                    "OAUTH_PHONE_VERIFICATION_REQUIRED",
                    "USER",
                    user.getId().toString(),
                    user.getAccountStatus(),
                    user.getAccountStatus(),
                    "Google sign-in requires phone verification before a session"
            );
            return GoogleOAuthResult.phoneRequired(user.getId(), ticket);
        } catch (DomainException ex) {
            auditTrailPort.recordCommitted(
                    null,
                    "OAUTH_LOGIN_FAILED",
                    "USER",
                    profile == null || profile.email() == null ? "unknown" : profile.email(),
                    null,
                    null,
                    ex.getCode()
            );
            return GoogleOAuthResult.rejected(ex.getCode());
        }
    }

    @Transactional
    public void enrollPhone(String ticket, String phoneNumber) {
        OAuthPhoneTicket stored = requireUsableTicket(ticket);
        UserAccount user = userAccountRepository.findById(stored.getUserId())
                .orElseThrow(() -> invalidTicket());
        rejectIfRestricted(user);
        if (user.isPhoneVerified()) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "PHONE_ALREADY_VERIFIED",
                    "This phone number is already verified."
            );
        }
        String normalizedPhone = phoneNumber.trim();
        userAccountRepository.findByPhoneNumber(normalizedPhone).ifPresent(owner -> {
            if (!owner.getId().equals(user.getId())) {
                throw new DomainException(
                        HttpStatus.CONFLICT,
                        "PHONE_ALREADY_REGISTERED",
                        "An account with this phone number already exists."
                );
            }
        });
        user.assignUnverifiedPhone(normalizedPhone);
        stored.markUsed();
        phoneTicketRepository.findAllByUserIdAndUsedAtIsNull(user.getId()).forEach(OAuthPhoneTicket::markUsed);
        phoneVerificationService.sendOtpForUser(user);
        auditTrailPort.record(
                user.getId(),
                "OAUTH_PHONE_ENROLLED",
                "USER",
                user.getId().toString(),
                null,
                user.getAccountStatus(),
                "Phone number enrolled after Google sign-in"
        );
    }

    private GoogleProfile validate(GoogleProfile profile) {
        if (profile == null
                || !StringUtils.hasText(profile.subject())
                || !StringUtils.hasText(profile.email())
                || !profile.emailVerified()) {
            throw new DomainException(
                    HttpStatus.UNAUTHORIZED,
                    "OAUTH_RESPONSE_INVALID",
                    "The Google identity response could not be validated."
            );
        }
        return new GoogleProfile(
                profile.subject().trim(),
                profile.email().trim().toLowerCase(Locale.ROOT),
                true,
                StringUtils.hasText(profile.firstName()) ? profile.firstName().trim() : "Google",
                StringUtils.hasText(profile.lastName()) ? profile.lastName().trim() : "User"
        );
    }

    private UserAccount resolveAccount(GoogleProfile profile) {
        return oauthIdentityRepository.findByProviderAndProviderSubject(PROVIDER, profile.subject())
                .map(identity -> {
                    UserAccount user = userAccountRepository.findById(identity.getUserId())
                            .orElseThrow(() -> new DomainException(
                                    HttpStatus.UNAUTHORIZED,
                                    "OAUTH_RESPONSE_INVALID",
                                    "The Google identity response could not be validated."
                            ));
                    rejectIfRestricted(user);
                    return user;
                })
                .orElseGet(() -> linkOrCreate(profile));
    }

    private UserAccount linkOrCreate(GoogleProfile profile) {
        UserAccount existing = userAccountRepository.findByEmailIgnoreCase(profile.email()).orElse(null);
        if (existing != null) {
            rejectIfRestricted(existing);
            oauthIdentityRepository.findByUserIdAndProvider(existing.getId(), PROVIDER).ifPresent(linked -> {
                if (!linked.getProviderSubject().equals(profile.subject())) {
                    throw new DomainException(
                            HttpStatus.CONFLICT,
                            "OAUTH_IDENTITY_CONFLICT",
                            "This account is already linked to a different Google identity."
                    );
                }
            });
            oauthIdentityRepository.save(new OAuthIdentity(
                    UUID.randomUUID(),
                    existing.getId(),
                    PROVIDER,
                    profile.subject(),
                    profile.email()
            ));
            auditTrailPort.record(
                    existing.getId(),
                    "OAUTH_ACCOUNT_LINKED",
                    "USER",
                    existing.getId().toString(),
                    null,
                    existing.getAccountStatus(),
                    "Google identity linked to an existing account"
            );
            return existing;
        }

        UserAccount created = new UserAccount(
                UUID.randomUUID(),
                profile.email(),
                null,
                profile.firstName(),
                profile.lastName(),
                true,
                false,
                "PENDING_VERIFICATION"
        );
        UserAccount saved = userAccountRepository.save(created);
        userRoleRepository.save(new UserRole(UUID.randomUUID(), saved.getId(), "BUYER", "ACTIVE"));
        oauthIdentityRepository.save(new OAuthIdentity(
                UUID.randomUUID(),
                saved.getId(),
                PROVIDER,
                profile.subject(),
                profile.email()
        ));
        auditTrailPort.record(
                saved.getId(),
                "OAUTH_ACCOUNT_CREATED",
                "USER",
                saved.getId().toString(),
                null,
                saved.getAccountStatus(),
                "Google identity created a pending account"
        );
        return saved;
    }

    private void rejectIfRestricted(UserAccount user) {
        String status = user.getAccountStatus();
        if ("SUSPENDED".equals(status) || "DEACTIVATED".equals(status) || "ANONYMIZED".equals(status)) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_" + status,
                    "This account is not permitted to authenticate."
            );
        }
    }

    private boolean isPermitted(UserAccount user) {
        return "ACTIVE".equals(user.getAccountStatus()) && user.isEmailVerified() && user.isPhoneVerified();
    }

    private String issuePhoneTicket(UserAccount user) {
        phoneTicketRepository.findAllByUserIdAndUsedAtIsNull(user.getId()).forEach(OAuthPhoneTicket::markUsed);
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        phoneTicketRepository.save(new OAuthPhoneTicket(
                UUID.randomUUID(),
                user.getId(),
                TokenHashes.sha256(raw),
                Instant.now().plus(TICKET_TTL)
        ));
        return raw;
    }

    private OAuthPhoneTicket requireUsableTicket(String ticket) {
        if (!StringUtils.hasText(ticket)) {
            throw invalidTicket();
        }
        OAuthPhoneTicket stored = phoneTicketRepository.findByTokenHash(TokenHashes.sha256(ticket.trim()))
                .orElseThrow(this::invalidTicket);
        if (!stored.isUsableAt(Instant.now())) {
            throw invalidTicket();
        }
        return stored;
    }

    private DomainException invalidTicket() {
        return new DomainException(
                HttpStatus.BAD_REQUEST,
                "OAUTH_TICKET_INVALID",
                "The Google phone-verification ticket is invalid or has expired."
        );
    }
}
