package com.artcenter.communication.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "notification_email_deliveries",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_notification_email_delivery_notification",
                columnNames = "notification_id"
        )
)
public class NotificationEmailDelivery {

    @Id
    private UUID id;

    @Column(name = "notification_id", nullable = false)
    private UUID notificationId;

    @Column(name = "recipient_id", nullable = false)
    private UUID recipientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private NotificationEmailDeliveryStatus status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "failure_code", length = 80)
    private String failureCode;

    @Column(nullable = false)
    private boolean retryable;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected NotificationEmailDelivery() {
    }

    public NotificationEmailDelivery(UUID notificationId, UUID recipientId) {
        this.id = UUID.randomUUID();
        this.notificationId = notificationId;
        this.recipientId = recipientId;
        this.status = NotificationEmailDeliveryStatus.PENDING;
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getNotificationId() {
        return notificationId;
    }

    public UUID getRecipientId() {
        return recipientId;
    }

    public NotificationEmailDeliveryStatus getStatus() {
        return status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public boolean isDue(Instant now) {
        return status == NotificationEmailDeliveryStatus.PENDING
                && (nextAttemptAt == null || !nextAttemptAt.isAfter(now));
    }

    public void recordSuccess(Instant now) {
        attemptCount++;
        status = NotificationEmailDeliveryStatus.SENT;
        failureCode = null;
        retryable = false;
        nextAttemptAt = null;
        completedAt = now;
    }

    public void recordFailure(
            String failureCode,
            boolean canRetry,
            Instant nextAttemptAt,
            int maximumAttempts,
            Instant now
    ) {
        attemptCount++;
        this.failureCode = failureCode;
        this.retryable = canRetry && attemptCount < maximumAttempts;
        this.nextAttemptAt = this.retryable ? nextAttemptAt : null;
        this.status = this.retryable
                ? NotificationEmailDeliveryStatus.PENDING
                : NotificationEmailDeliveryStatus.FAILED;
        this.completedAt = this.retryable ? null : now;
    }

    public void markSkipped(Instant now) {
        status = NotificationEmailDeliveryStatus.SKIPPED;
        retryable = false;
        nextAttemptAt = null;
        completedAt = now;
    }
}
