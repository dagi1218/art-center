package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.EmailDeliveryCategory;
import com.artcenter.common.ports.EmailSenderPort;
import com.artcenter.identity.domain.PasswordResetToken;
import com.artcenter.identity.domain.RefreshToken;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.PasswordResetTokenRepository;
import com.artcenter.identity.infrastructure.RefreshTokenRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

/**
 * Issues and consumes single-use password recovery tokens (ART-19).
 * Responses never reveal whether an email address is registered.
 */
@Service
public class PasswordRecoveryService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Logger log = LoggerFactory.getLogger(PasswordRecoveryService.class);

    private final UserAccountRepository userAccountRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final EmailSenderPort emailSenderPort;
    private final PasswordEncoder passwordEncoder;
    private final AttemptRateLimiter rateLimiter;
    private final AuditTrailPort auditTrailPort;
    private final Duration tokenLifetime;
    private final int maxRequestsPerHour;
    private final String frontendBaseUrl;

    public PasswordRecoveryService(
            UserAccountRepository userAccountRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            RefreshTokenRepository refreshTokenRepository,
            EmailSenderPort emailSenderPort,
            PasswordEncoder passwordEncoder,
            AttemptRateLimiter rateLimiter,
            AuditTrailPort auditTrailPort,
            @Value("${artcenter.verification.password-reset-token-expiration-minutes:30}") long tokenExpirationMinutes,
            @Value("${artcenter.verification.password-reset-max-per-hour:5}") int maxRequestsPerHour,
            @Value("${artcenter.frontend.base-url:http://localhost:3000}") String frontendBaseUrl
    ) {
        this.userAccountRepository = userAccountRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.emailSenderPort = emailSenderPort;
        this.passwordEncoder = passwordEncoder;
        this.rateLimiter = rateLimiter;
        this.auditTrailPort = auditTrailPort;
        this.tokenLifetime = Duration.ofMinutes(tokenExpirationMinutes);
        this.maxRequestsPerHour = maxRequestsPerHour;
        this.frontendBaseUrl = frontendBaseUrl.replaceAll("/+$", "");
    }

    @Transactional
    public void requestReset(String email) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        String rateKey = "password-reset:" + normalizedEmail;
        if (!rateLimiter.tryAcquire(rateKey, maxRequestsPerHour, Duration.ofHours(1))) {
            throw new DomainException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "PASSWORD_RESET_RATE_LIMITED",
                    "Please wait before requesting another password reset."
            );
        }

        userAccountRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(user -> user.getPasswordHash() != null)
                .ifPresent(this::issueAndDeliver);
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        PasswordResetToken token = passwordResetTokenRepository.findByTokenHash(TokenHashes.sha256(rawToken))
                .orElseThrow(this::invalidToken);
        if (!token.isUsableAt(Instant.now())) {
            throw invalidToken();
        }

        UserAccount user = userAccountRepository.findById(token.getUserId()).orElseThrow(this::invalidToken);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        token.markUsed();
        passwordResetTokenRepository.findAllByUserIdAndUsedAtIsNull(user.getId())
                .forEach(PasswordResetToken::markUsed);
        refreshTokenRepository.findAllByUserIdAndRevokedAtIsNull(user.getId()).forEach(RefreshToken::revoke);

        auditTrailPort.record(
                user.getId(),
                "PASSWORD_RESET",
                "USER",
                user.getId().toString(),
                null,
                "PASSWORD_UPDATED",
                "Existing refresh sessions revoked"
        );
    }

    private void issueAndDeliver(UserAccount user) {
        passwordResetTokenRepository.findAllByUserIdAndUsedAtIsNull(user.getId())
                .forEach(PasswordResetToken::markUsed);

        String rawToken = generateToken();
        passwordResetTokenRepository.save(new PasswordResetToken(
                UUID.randomUUID(),
                user.getId(),
                TokenHashes.sha256(rawToken),
                Instant.now().plus(tokenLifetime)
        ));

        String resetUrl = frontendBaseUrl + "/reset-password?token=" + rawToken;
        try {
            emailSenderPort.send(
                    user.getEmail(),
                    "Reset your ArtCenter password",
                    "Reset your ArtCenter password by opening this link:\n\n"
                            + resetUrl
                            + "\n\nThis link expires in " + tokenLifetime.toMinutes()
                            + " minutes and can be used once.",
                    EmailDeliveryCategory.PASSWORD_RESET
            );
        } catch (RuntimeException ex) {
            log.error(
                    "Password reset delivery failed: userId={}, exceptionType={}",
                    user.getId(),
                    ex.getClass().getSimpleName()
            );
        }
    }

    private DomainException invalidToken() {
        return new DomainException(
                HttpStatus.BAD_REQUEST,
                "INVALID_OR_EXPIRED_PASSWORD_RESET_TOKEN",
                "The password reset token is invalid or has expired."
        );
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
