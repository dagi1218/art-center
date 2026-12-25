package com.artcenter.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Administrator-issued invitation to apply for Curator authorization (ART-65, FR-GOV-001).
 * Accepting an invitation links to an application and grants no CURATOR privileges directly.
 */
@Entity
@Table(name = "curator_invitations")
public class CuratorInvitation {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 128)
    private String token;

    @Column(name = "invitee_email", nullable = false, length = 255)
    private String inviteeEmail;

    @Column(name = "invited_by_id", nullable = false)
    private UUID invitedById;

    @Column(columnDefinition = "TEXT")
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private InvitationStatus status = InvitationStatus.ISSUED;

    @Column(name = "accepted_by_id")
    private UUID acceptedById;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CuratorInvitation() {
    }

    public CuratorInvitation(
            UUID id,
            String token,
            String inviteeEmail,
            UUID invitedById,
            String note,
            Instant expiresAt
    ) {
        this.id = id;
        this.token = token;
        this.inviteeEmail = inviteeEmail;
        this.invitedById = invitedById;
        this.note = note;
        this.status = InvitationStatus.ISSUED;
        this.expiresAt = expiresAt;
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

    public boolean isExpired(Instant now) {
        return expiresAt != null && expiresAt.isBefore(now);
    }

    public void markExpired() {
        this.status = InvitationStatus.EXPIRED;
    }

    public void accept(UUID userId, Instant now) {
        this.status = InvitationStatus.ACCEPTED;
        this.acceptedById = userId;
        this.acceptedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public String getToken() {
        return token;
    }

    public String getInviteeEmail() {
        return inviteeEmail;
    }

    public UUID getInvitedById() {
        return invitedById;
    }

    public String getNote() {
        return note;
    }

    public InvitationStatus getStatus() {
        return status;
    }

    public UUID getAcceptedById() {
        return acceptedById;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
