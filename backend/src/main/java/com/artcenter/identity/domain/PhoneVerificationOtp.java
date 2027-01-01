package com.artcenter.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Single-use, time-limited SMS OTP. Only a SHA-256 hash of the code is persisted.
 */
@Entity
@Table(name = "phone_verification_otps")
public class PhoneVerificationOtp {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "phone_number", nullable = false, length = 32)
    private String phoneNumber;

    @Column(name = "otp_hash", nullable = false, length = 64)
    private String otpHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PhoneVerificationOtp() {
    }

    public PhoneVerificationOtp(
            UUID id,
            UUID userId,
            String phoneNumber,
            String otpHash,
            Instant expiresAt
    ) {
        this.id = id;
        this.userId = userId;
        this.phoneNumber = phoneNumber;
        this.otpHash = otpHash;
        this.expiresAt = expiresAt;
        this.attemptCount = 0;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public boolean isUsableAt(Instant now, int maxAttempts) {
        return usedAt == null && expiresAt.isAfter(now) && attemptCount < maxAttempts;
    }

    public boolean matches(String candidateHash) {
        return otpHash.equals(candidateHash);
    }

    public void recordFailedAttempt(int maxAttempts) {
        this.attemptCount += 1;
        if (this.attemptCount >= maxAttempts) {
            markUsed();
        }
    }

    public void markUsed() {
        this.usedAt = Instant.now();
    }

    public UUID getUserId() {
        return userId;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public Instant getUsedAt() {
        return usedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
