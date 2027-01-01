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
@Table(name = "sensitive_artwork_changes")
public class SensitiveArtworkChange {
    @Id private UUID id;
    @Column(name = "artwork_id", nullable = false) private UUID artworkId;
    @Column(name = "owner_id", nullable = false) private UUID ownerId;
    @Enumerated(EnumType.STRING) @Column(name = "change_type", nullable = false, length = 32) private SensitiveChangeType changeType;
    @Column(name = "requested_value", nullable = false, length = 2500) private String requestedValue;
    @Column(name = "evidence_reference", nullable = false, length = 1000) private String evidenceReference;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private SensitiveChangeStatus status = SensitiveChangeStatus.PENDING;
    @Column(name = "reviewer_id") private UUID reviewerId;
    @Column(name = "decision_note", length = 1000) private String decisionNote;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "decided_at") private Instant decidedAt;

    protected SensitiveArtworkChange() { }

    public SensitiveArtworkChange(UUID id, UUID artworkId, UUID ownerId, SensitiveChangeType changeType,
                                  String requestedValue, String evidenceReference) {
        this.id = id;
        this.artworkId = artworkId;
        this.ownerId = ownerId;
        this.changeType = changeType;
        this.requestedValue = requestedValue;
        this.evidenceReference = evidenceReference;
    }

    @PrePersist void onCreate() { createdAt = Instant.now(); }

    public void decide(UUID reviewer, SensitiveChangeStatus decision, String note) {
        if (status != SensitiveChangeStatus.PENDING) throw new IllegalStateException("Change is already decided.");
        if (decision == SensitiveChangeStatus.PENDING) throw new IllegalArgumentException("A final review decision is required.");
        status = decision;
        reviewerId = reviewer;
        decisionNote = note;
        decidedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getArtworkId() { return artworkId; }
    public UUID getOwnerId() { return ownerId; }
    public SensitiveChangeType getChangeType() { return changeType; }
    public String getRequestedValue() { return requestedValue; }
    public String getEvidenceReference() { return evidenceReference; }
    public SensitiveChangeStatus getStatus() { return status; }
    public UUID getReviewerId() { return reviewerId; }
    public String getDecisionNote() { return decisionNote; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDecidedAt() { return decidedAt; }
}
