package com.artcenter.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Tracked personal-data export, deletion, or anonymization request (ART-22, ART-97).
 */
@Entity
@Table(name = "privacy_requests")
public class PrivacyRequest {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "request_type", nullable = false, length = 32)
    private String requestType;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(columnDefinition = "TEXT")
    private String outcome;

    @Column(name = "retained_records", columnDefinition = "TEXT")
    private String retainedRecords;

    @Column(name = "export_payload", columnDefinition = "TEXT")
    private String exportPayload;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected PrivacyRequest() {
    }

    public PrivacyRequest(UUID id, UUID userId, String requestType) {
        this.id = id;
        this.userId = userId;
        this.requestType = requestType;
        this.status = "PENDING";
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public void complete(String outcome, String retainedRecords, String exportPayload) {
        this.status = "COMPLETED";
        this.outcome = outcome;
        this.retainedRecords = retainedRecords;
        this.exportPayload = exportPayload;
        this.completedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getRequestType() {
        return requestType;
    }

    public String getStatus() {
        return status;
    }

    public String getOutcome() {
        return outcome;
    }

    public String getRetainedRecords() {
        return retainedRecords;
    }

    public String getExportPayload() {
        return exportPayload;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
