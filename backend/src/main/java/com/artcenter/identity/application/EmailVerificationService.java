package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.EmailSenderPort;
import com.artcenter.common.ports.EmailDeliveryCategory;
import com.artcenter.identity.api.UserProfileResponse;
import com.artcenter.identity.domain.EmailVerificationToken;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.EmailVerificationTokenRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Issues and consumes one-time email verification tokens for ART-14.
 */
@Service
@Transactional
public class EmailVerificationService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final EmailVerificationTokenRepository tokenRepository;
    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;
    private final EmailSenderPort emailSenderPort;
    private final AttemptRateLimiter rateLimiter;
    private final Duration tokenLifetime;
    private final Duration resendCooldown;
    private final int resendMaxPerHour;
    private final String frontendBaseUrl;

    private static final Logger log =
        LoggerFactory.getLogger(EmailVerificationService.class);

    public EmailVerificationService(
            EmailVerificationTokenRepository tokenRepository,
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository,
            EmailSenderPort emailSenderPort,
            AttemptRateLimiter rateLimiter,
            @Value("${artcenter.verification.email-token-expiration-minutes:30}") long tokenExpirationMinutes,
            @Value("${artcenter.verification.email-resend-cooldown-seconds:60}") long resendCooldownSeconds,
            @Value("${artcenter.verification.email-resend-max-per-hour:5}") int resendMaxPerHour,
            @Value("${artcenter.frontend.base-url:http://localhost:3000}") String frontendBaseUrl
    ) {
        this.tokenRepository = tokenRepository;
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.emailSenderPort = emailSenderPort;
        this.rateLimiter = rateLimiter;
        this.tokenLifetime = Duration.ofMinutes(tokenExpirationMinutes);
        this.resendCooldown = Duration.ofSeconds(resendCooldownSeconds);
        this.resendMaxPerHour = resendMaxPerHour;
        this.frontendBaseUrl = frontendBaseUrl.replaceAll("/+$", "");
    }

    @Transactional(noRollbackFor = DomainException.class)
    public void sendVerification(UserAccount user) {
        issueAndDeliver(user);
    }

    @Transactional(noRollbackFor = DomainException.class)
    public void resend(String email) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        String rateKey = "email-resend:" + normalizedEmail;
        if (rateLimiter.isCoolingDown(rateKey, resendCooldown)
                || !rateLimiter.tryAcquire(rateKey, resendMaxPerHour, Duration.ofHours(1))) {
            throw new DomainException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "EMAIL_VERIFICATION_RATE_LIMITED",
                    "Please wait before requesting another verification email."
            );
        }

        userAccountRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(user -> !user.isEmailVerified())
                .ifPresent(this::issueAndDeliver);
    }

    public UserProfileResponse verify(String rawToken) {
        EmailVerificationToken token = tokenRepository.findByTokenHash(TokenHashes.sha256(rawToken))
                .orElseThrow(this::invalidToken);
        if (!token.isUsableAt(Instant.now())) {
            throw invalidToken();
        }

        UserAccount user = userAccountRepository.findById(token.getUserId())
                .orElseThrow(this::invalidToken);
        user.markEmailVerified();
        token.markUsed();
        tokenRepository.findAllByUserIdAndUsedAtIsNull(user.getId()).forEach(EmailVerificationToken::markUsed);

        Set<String> roles = userRoleRepository
                .findAllByUserIdAndAuthorizationState(user.getId(), "ACTIVE")
                .stream()
                .map(UserRole::getRoleType)
                .collect(Collectors.toUnmodifiableSet());
        return UserProfileResponse.from(user, roles);
    }

    private void issueAndDeliver(UserAccount user) {
        tokenRepository.findAllByUserIdAndUsedAtIsNull(user.getId()).forEach(EmailVerificationToken::markUsed);

        String rawToken = generateToken();
        EmailVerificationToken token = tokenRepository.save(new EmailVerificationToken(
                UUID.randomUUID(),
                user.getId(),
                TokenHashes.sha256(rawToken),
                Instant.now().plus(tokenLifetime)
        ));

        String verificationUrl = frontendBaseUrl + "/verify?token=" + rawToken;
        try {
            emailSenderPort.send(
                    user.getEmail(),
                    "Verify your ArtCenter email address",
                    "Welcome to ArtCenter. Verify your email address by opening this link:\n\n"
                            + verificationUrl
                            + "\n\nThis link expires in " + tokenLifetime.toMinutes() + " minutes.",
                    EmailDeliveryCategory.VERIFICATION
            );
        } catch (RuntimeException ex) {
                token.markUsed();

                log.error(
                        "Email verification delivery failed: userId={}, exceptionType={}",
                        user.getId(),
                        ex.getClass().getSimpleName()
                );

                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "EMAIL_DELIVERY_FAILED",
                        "The verification email could not be delivered."
                );
            }
    }

    private DomainException invalidToken() {
        return new DomainException(
                HttpStatus.BAD_REQUEST,
                "INVALID_OR_EXPIRED_EMAIL_TOKEN",
                "The email verification token is invalid or has expired."
        );
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
