package com.artcenter.artwork.domain;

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
@Table(name = "artwork_submissions")
public class ArtworkSubmission {
    @Id private UUID id;
    @Column(name = "artwork_id", nullable = false) private UUID artworkId;
    @Column(name = "owner_id", nullable = false) private UUID ownerId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private ArtworkSubmissionType type;
    @Column(name = "target_reference", nullable = false, length = 160) private String targetReference;
    @Column(name = "submission_details", nullable = false, length = 2500) private String details;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private ArtworkReviewStatus status = ArtworkReviewStatus.PENDING;
    @Column(name = "reviewer_id") private UUID reviewerId;
    @Column(name = "decision_note", length = 1000) private String decisionNote;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "decided_at") private Instant decidedAt;

    protected ArtworkSubmission() { }

    public ArtworkSubmission(UUID id, UUID artworkId, UUID ownerId, ArtworkSubmissionType type,
                             String targetReference, String details) {
        this.id = id;
        this.artworkId = artworkId;
        this.ownerId = ownerId;
        this.type = type;
        this.targetReference = targetReference;
        this.details = details;
    }

    @PrePersist void onCreate() { createdAt = Instant.now(); }

    public void decide(UUID reviewer, ArtworkReviewStatus decision, String note) {
        if (status != ArtworkReviewStatus.PENDING) throw new IllegalStateException("Submission is already decided.");
        if (decision == ArtworkReviewStatus.PENDING) throw new IllegalArgumentException("A final review decision is required.");
        status = decision;
        reviewerId = reviewer;
        decisionNote = note;
        decidedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getArtworkId() { return artworkId; }
    public UUID getOwnerId() { return ownerId; }
    public ArtworkSubmissionType getType() { return type; }
    public String getTargetReference() { return targetReference; }
    public String getDetails() { return details; }
    public ArtworkReviewStatus getStatus() { return status; }
    public UUID getReviewerId() { return reviewerId; }
    public String getDecisionNote() { return decisionNote; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDecidedAt() { return decidedAt; }
}
