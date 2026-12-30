package com.artcenter.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Core user account projection matching V1__init.sql users table.
 */
@Entity
@Table(name = "users")
public class UserAccount {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "phone_number", unique = true)
    private String phoneNumber;

    @Column(name = "password_hash")
    private String passwordHash;

    @Column(name = "first_name", nullable = false)
    private String firstName;

    @Column(name = "last_name", nullable = false)
    private String lastName;

    @Column(length = 500)
    private String bio;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Column(name = "phone_verified", nullable = false)
    private boolean phoneVerified;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "phone_verified_at")
    private Instant phoneVerifiedAt;

    @Column(name = "account_status", nullable = false)
    private String accountStatus = "PENDING_VERIFICATION";

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    @Column(name = "suspended_at")
    private Instant suspendedAt;

    @Column(name = "suspended_by")
    private UUID suspendedBy;

    @Column(name = "suspension_reason", length = 1000)
    private String suspensionReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserAccount() {
    }

    public UserAccount(
            UUID id,
            String email,
            String phoneNumber,
            String firstName,
            String lastName,
            boolean emailVerified,
            boolean phoneVerified,
            String accountStatus
    ) {
        this.id = id;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.firstName = firstName;
        this.lastName = lastName;
        this.emailVerified = emailVerified;
        this.phoneVerified = phoneVerified;
        this.accountStatus = accountStatus;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    /**
     * Returns the encoded password for internal authentication checks only.
     * This value must never be included in an API response.
     */
    public String getPasswordHash() {
        return passwordHash;
    }

    /**
     * Stores an already encoded password. Plaintext passwords must never reach persistence.
     */
    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public void deactivate() {
        this.accountStatus = "DEACTIVATED";
        this.deactivatedAt = Instant.now();
        this.suspendedAt = null;
        this.suspendedBy = null;
        this.suspensionReason = null;
    }

    public void suspend(UUID actorId, String reason) {
        this.accountStatus = "SUSPENDED";
        this.suspendedAt = Instant.now();
        this.suspendedBy = actorId;
        this.suspensionReason = reason;
    }

    public void suspendForModeration() {
        suspend(null, "Suspended after moderation review");
    }

    public void reinstate() {
        this.accountStatus = emailVerified && phoneVerified ? "ACTIVE" : "PENDING_VERIFICATION";
        this.deactivatedAt = null;
        this.suspendedAt = null;
        this.suspendedBy = null;
        this.suspensionReason = null;
    }

    public boolean isModerationSuspended() {
        return "SUSPENDED".equals(accountStatus) && suspendedBy == null
                && "Suspended after moderation review".equals(suspensionReason);
    }

    public void anonymize() {
        this.email = "deleted-" + this.id + "@anonymized.invalid";
        this.phoneNumber = null;
        this.passwordHash = null;
        this.firstName = "Deleted";
        this.lastName = "User";
        this.bio = null;
        this.emailVerified = false;
        this.phoneVerified = false;
        this.emailVerifiedAt = null;
        this.phoneVerifiedAt = null;
        this.accountStatus = "ANONYMIZED";
        this.deactivatedAt = null;
        this.suspendedAt = null;
        this.suspendedBy = null;
        this.suspensionReason = null;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getBio() {
        return bio;
    }

    public void updateBasicProfile(String firstName, String lastName, String bio) {
        if (firstName != null) {
            this.firstName = firstName;
        }
        if (lastName != null) {
            this.lastName = lastName;
        }
        if (bio != null) {
            this.bio = bio.isBlank() ? null : bio;
        }
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public boolean isPhoneVerified() {
        return phoneVerified;
    }

    public Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    public Instant getPhoneVerifiedAt() {
        return phoneVerifiedAt;
    }

    public String getAccountStatus() {
        return accountStatus;
    }

    public Instant getDeactivatedAt() {
        return deactivatedAt;
    }

    public Instant getSuspendedAt() {
        return suspendedAt;
    }

    public UUID getSuspendedBy() {
        return suspendedBy;
    }

    public String getSuspensionReason() {
        return suspensionReason;
    }

    public void markEmailVerified() {
        this.emailVerified = true;
        this.emailVerifiedAt = Instant.now();
        activateWhenContactVerified();
    }

    public void markPhoneVerified() {
        this.phoneVerified = true;
        this.phoneVerifiedAt = Instant.now();
        activateWhenContactVerified();
    }

    public void assignUnverifiedPhone(String phoneNumber) {
        if (this.phoneVerified) {
            throw new IllegalStateException("A verified phone number cannot be replaced here.");
        }
        this.phoneNumber = phoneNumber;
    }

    private void activateWhenContactVerified() {
        if (emailVerified && phoneVerified && "PENDING_VERIFICATION".equals(accountStatus)) {
            this.accountStatus = "ACTIVE";
        }
    }
}
