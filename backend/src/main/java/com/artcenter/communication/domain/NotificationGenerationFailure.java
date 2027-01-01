package com.artcenter.communication.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification_generation_failures")
public class NotificationGenerationFailure {

    @Id
    private UUID id;

    @Column(name = "event_type", nullable = false, length = 80)
    private String eventType;

    @Column(name = "exception_type", nullable = false, length = 160)
    private String exceptionType;

    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    @Column(name = "failed_at", nullable = false)
    private Instant failedAt;

    protected NotificationGenerationFailure() {
    }

    public NotificationGenerationFailure(
            UUID id,
            String eventType,
            String exceptionType,
            String correlationId,
            Instant failedAt
    ) {
        this.id = id;
        this.eventType = eventType;
        this.exceptionType = exceptionType;
        this.correlationId = correlationId;
        this.failedAt = failedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getEventType() {
        return eventType;
    }

    public String getExceptionType() {
        return exceptionType;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public Instant getFailedAt() {
        return failedAt;
    }
}