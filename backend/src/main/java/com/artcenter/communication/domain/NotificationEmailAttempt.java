package com.artcenter.communication.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification_email_attempts")
public class NotificationEmailAttempt {

    @Id
    private UUID id;

    @Column(name = "delivery_id", nullable = false)
    private UUID deliveryId;

    @Column(nullable = false, length = 32)
    private String provider;

    @Column(nullable = false)
    private boolean delivered;

    @Column(nullable = false)
    private boolean retryable;

    @Column(name = "failure_code", length = 80)
    private String failureCode;

    @Column(name = "attempted_at", nullable = false, updatable = false)
    private Instant attemptedAt;

    protected NotificationEmailAttempt() {
    }

    public NotificationEmailAttempt(
            UUID deliveryId,
            String provider,
            boolean delivered,
            boolean retryable,
            String failureCode,
            Instant attemptedAt
    ) {
        this.id = UUID.randomUUID();
        this.deliveryId = deliveryId;
        this.provider = provider;
        this.delivered = delivered;
        this.retryable = retryable;
        this.failureCode = failureCode;
        this.attemptedAt = attemptedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getDeliveryId() {
        return deliveryId;
    }

    public String getProvider() {
        return provider;
    }

    public boolean isDelivered() {
        return delivered;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public Instant getAttemptedAt() {
        return attemptedAt;
    }
}
