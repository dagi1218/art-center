package com.artcenter.trust.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "moderation_appeals")
public class ModerationAppeal {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "enforcement_id", nullable = false, updatable = false)
    private UUID enforcementId;

    @Column(name = "appellant_id", nullable = false, updatable = false)
    private UUID appellantId;

    @Column(nullable = false, updatable = false, length = 2000)
    private String explanation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ModerationAppealStatus status;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    @Column(name = "reviewer_id")
    private UUID reviewerId;

    @Column(name = "reviewer_reason", length = 1000)
    private String reviewerReason;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    protected ModerationAppeal() {
    }

    public ModerationAppeal(UUID enforcementId, UUID appellantId, String explanation) {
        this.id = UUID.randomUUID();
        this.enforcementId = enforcementId;
        this.appellantId = appellantId;
        this.explanation = explanation.trim();
        this.status = ModerationAppealStatus.PENDING;
    }

    public void decide(UUID reviewerId, ModerationAppealStatus outcome, String reason) {
        if (status != ModerationAppealStatus.PENDING) {
            throw new IllegalStateException("Only pending appeals can be decided.");
        }
        if (reviewerId == null || outcome == null || outcome == ModerationAppealStatus.PENDING
                || reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Reviewer, final outcome, and reason are required.");
        }
        this.reviewerId = reviewerId;
        this.status = outcome;
        this.reviewerReason = reason.trim();
        this.reviewedAt = Instant.now();
    }

    @PrePersist
    protected void onCreate() {
        if (submittedAt == null) submittedAt = Instant.now();
        if (status == null) status = ModerationAppealStatus.PENDING;
    }

    public UUID getId() { return id; }
    public UUID getEnforcementId() { return enforcementId; }
    public UUID getAppellantId() { return appellantId; }
    public String getExplanation() { return explanation; }
    public ModerationAppealStatus getStatus() { return status; }
    public Instant getSubmittedAt() { return submittedAt; }
    public UUID getReviewerId() { return reviewerId; }
    public String getReviewerReason() { return reviewerReason; }
    public Instant getReviewedAt() { return reviewedAt; }
}
