package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.SmsSenderPort;
import com.artcenter.identity.api.UserProfileResponse;
import com.artcenter.identity.domain.PhoneVerificationOtp;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.PhoneVerificationOtpRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Issues and consumes hashed SMS OTP codes for mandatory phone verification (ART-15).
 */
@Service
@Transactional
public class PhoneVerificationService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final PhoneVerificationOtpRepository otpRepository;
    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;
    private final SmsSenderPort smsSenderPort;
    private final AttemptRateLimiter rateLimiter;
    private final Duration otpLifetime;
    private final Duration resendCooldown;
    private final int maxAttempts;
    private final int sendMaxPerHour;

    public PhoneVerificationService(
            PhoneVerificationOtpRepository otpRepository,
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository,
            SmsSenderPort smsSenderPort,
            AttemptRateLimiter rateLimiter,
            @Value("${artcenter.verification.sms-otp-expiration-minutes:10}") long otpExpirationMinutes,
            @Value("${artcenter.verification.sms-resend-cooldown-seconds:60}") long resendCooldownSeconds,
            @Value("${artcenter.verification.sms-otp-max-attempts:5}") int maxAttempts,
            @Value("${artcenter.verification.sms-send-max-per-hour:5}") int sendMaxPerHour
    ) {
        this.otpRepository = otpRepository;
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.smsSenderPort = smsSenderPort;
        this.rateLimiter = rateLimiter;
        this.otpLifetime = Duration.ofMinutes(otpExpirationMinutes);
        this.resendCooldown = Duration.ofSeconds(resendCooldownSeconds);
        this.maxAttempts = maxAttempts;
        this.sendMaxPerHour = sendMaxPerHour;
    }

    public void sendOtp(String phoneNumber) {
        String normalizedPhone = phoneNumber.trim();
        enforceSendLimits(normalizedPhone);
        try {
            userAccountRepository.findByPhoneNumber(normalizedPhone)
                    .filter(user -> !user.isPhoneVerified())
                    .ifPresent(this::issueAndDeliver);
        } catch (DomainException ex) {
            if (!"SMS_DELIVERY_FAILED".equals(ex.getCode())) {
                throw ex;
            }
        }
        rateLimiter.record("sms-send:" + normalizedPhone);
    }

    @Transactional(noRollbackFor = DomainException.class)
    public void sendOtpForUser(UserAccount user) {
        if (user.isPhoneVerified() || user.getPhoneNumber() == null) {
            return;
        }
        issueAndDeliver(user);
    }

    @Transactional(noRollbackFor = DomainException.class)
    public UserProfileResponse verify(String phoneNumber, String code) {
        String normalizedPhone = phoneNumber.trim();
        UserAccount user = userAccountRepository.findByPhoneNumber(normalizedPhone)
                .orElseThrow(this::invalidOtp);
        if (user.isPhoneVerified()) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "PHONE_ALREADY_VERIFIED",
                    "This phone number is already verified."
            );
        }
        if (userAccountRepository.existsByPhoneNumberAndPhoneVerifiedTrue(normalizedPhone)
                && !user.isPhoneVerified()) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "PHONE_ALREADY_REGISTERED",
                    "This phone number is already associated with another verified account."
            );
        }

        PhoneVerificationOtp otp = otpRepository
                .findFirstByPhoneNumberAndUsedAtIsNullOrderByCreatedAtDesc(normalizedPhone)
                .orElseThrow(this::invalidOtp);
        if (!otp.isUsableAt(Instant.now(), maxAttempts) || !otp.getUserId().equals(user.getId())) {
            throw invalidOtp();
        }
        if (!otp.matches(TokenHashes.sha256(code))) {
            otp.recordFailedAttempt(maxAttempts);
            throw invalidOtp();
        }

        otp.markUsed();
        user.markPhoneVerified();
        otpRepository.findAllByUserIdAndUsedAtIsNull(user.getId()).forEach(PhoneVerificationOtp::markUsed);

        Set<String> roles = userRoleRepository
                .findAllByUserIdAndAuthorizationState(user.getId(), "ACTIVE")
                .stream()
                .map(UserRole::getRoleType)
                .collect(Collectors.toUnmodifiableSet());
        return UserProfileResponse.from(user, roles);
    }

    private void enforceSendLimits(String phoneNumber) {
        String rateKey = "sms-send:" + phoneNumber;
        if (rateLimiter.isCoolingDown(rateKey, resendCooldown)
                || otpRepository.countByPhoneNumberAndCreatedAtAfter(phoneNumber, Instant.now().minus(Duration.ofHours(1)))
                >= sendMaxPerHour) {
            throw new DomainException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "SMS_OTP_RATE_LIMITED",
                    "Please wait before requesting another verification code."
            );
        }
    }

    private void issueAndDeliver(UserAccount user) {
        otpRepository.findAllByUserIdAndUsedAtIsNull(user.getId()).forEach(PhoneVerificationOtp::markUsed);

        String rawOtp = generateOtp();
        PhoneVerificationOtp otp = otpRepository.save(new PhoneVerificationOtp(
                UUID.randomUUID(),
                user.getId(),
                user.getPhoneNumber(),
                TokenHashes.sha256(rawOtp),
                Instant.now().plus(otpLifetime)
        ));

        try {
            smsSenderPort.sendOtp(user.getPhoneNumber(), rawOtp);
        } catch (RuntimeException ex) {
            otp.markUsed();
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "SMS_DELIVERY_FAILED",
                    "The verification code could not be delivered. Request another code to retry."
            );
        }
    }

    private DomainException invalidOtp() {
        return new DomainException(
                HttpStatus.BAD_REQUEST,
                "INVALID_OR_EXPIRED_SMS_OTP",
                "The SMS verification code is invalid or has expired."
        );
    }

    private String generateOtp() {
        return String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
    }
}
