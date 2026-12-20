package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.EmailSenderPort;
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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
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
    private final Duration tokenLifetime;
    private final String frontendBaseUrl;

    public EmailVerificationService(
            EmailVerificationTokenRepository tokenRepository,
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository,
            EmailSenderPort emailSenderPort,
            @Value("${artcenter.verification.email-token-expiration-minutes:30}") long tokenExpirationMinutes,
            @Value("${artcenter.frontend.base-url:http://localhost:3000}") String frontendBaseUrl
    ) {
        this.tokenRepository = tokenRepository;
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.emailSenderPort = emailSenderPort;
        this.tokenLifetime = Duration.ofMinutes(tokenExpirationMinutes);
        this.frontendBaseUrl = frontendBaseUrl.replaceAll("/+$", "");
    }

    public void sendVerification(UserAccount user) {
        String rawToken = generateToken();
        tokenRepository.save(new EmailVerificationToken(
                UUID.randomUUID(),
                user.getId(),
                hash(rawToken),
                Instant.now().plus(tokenLifetime)
        ));

        String verificationUrl = frontendBaseUrl + "/verify?token=" + rawToken;
        emailSenderPort.send(
                user.getEmail(),
                "Verify your ArtCenter email address",
                "Welcome to ArtCenter. Verify your email address by opening this link:\n\n"
                        + verificationUrl
                        + "\n\nThis link expires in " + tokenLifetime.toMinutes() + " minutes."
        );
    }

    public UserProfileResponse verify(String rawToken) {
        EmailVerificationToken token = tokenRepository.findByTokenHash(hash(rawToken))
                .orElseThrow(this::invalidToken);
        if (!token.isUsableAt(Instant.now())) {
            throw invalidToken();
        }

        UserAccount user = userAccountRepository.findById(token.getUserId())
                .orElseThrow(this::invalidToken);
        user.markEmailVerified();
        token.markUsed();

        Set<String> roles = userRoleRepository
                .findAllByUserIdAndAuthorizationState(user.getId(), "ACTIVE")
                .stream()
                .map(UserRole::getRoleType)
                .collect(Collectors.toUnmodifiableSet());
        return UserProfileResponse.from(user, roles);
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

    private String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime.", ex);
        }
    }
}
