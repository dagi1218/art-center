package com.artcenter.common.storage.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "storage_operation_attempts")
public class StorageOperationAttempt {

    @Id
    private UUID id;

    @Column(nullable = false, length = 16)
    private String operation;

    @Column(nullable = false, length = 32)
    private String provider;

    @Column(nullable = false)
    private boolean successful;

    @Column(name = "failure_code", length = 80)
    private String failureCode;

    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    @Column(name = "attempted_at", nullable = false)
    private Instant attemptedAt;

    protected StorageOperationAttempt() {
    }

    public StorageOperationAttempt(
            UUID id,
            String operation,
            String provider,
            boolean successful,
            String failureCode,
            String correlationId,
            Instant attemptedAt
    ) {
        this.id = id;
        this.operation = operation;
        this.provider = provider;
        this.successful = successful;
        this.failureCode = failureCode;
        this.correlationId = correlationId;
        this.attemptedAt = attemptedAt;
    }

    public UUID getId() { return id; }
    public String getOperation() { return operation; }
    public String getProvider() { return provider; }
    public boolean isSuccessful() { return successful; }
    public String getFailureCode() { return failureCode; }
    public String getCorrelationId() { return correlationId; }
    public Instant getAttemptedAt() { return attemptedAt; }
}