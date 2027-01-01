package com.artcenter.common.email.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "email_delivery_attempts")
public class EmailDeliveryAttempt {

    @Id
    private UUID id;

    @Column(nullable = false, length = 32)
    private String category;

    @Column(nullable = false, length = 32)
    private String provider;

    @Column(nullable = false)
    private boolean delivered;

    @Column(name = "failure_code", length = 80)
    private String failureCode;

    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    @Column(name = "attempted_at", nullable = false, updatable = false)
    private Instant attemptedAt;

    protected EmailDeliveryAttempt() {
    }

    public EmailDeliveryAttempt(
            UUID id,
            String category,
            String provider,
            boolean delivered,
            String failureCode,
            String correlationId,
            Instant attemptedAt
    ) {
        this.id = id;
        this.category = category;
        this.provider = provider;
        this.delivered = delivered;
        this.failureCode = failureCode;
        this.correlationId = correlationId;
        this.attemptedAt = attemptedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getCategory() {
        return category;
    }

    public String getProvider() {
        return provider;
    }

    public boolean isDelivered() {
        return delivered;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public Instant getAttemptedAt() {
        return attemptedAt;
    }
}