package com.artcenter.communication.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification_dispatch_audits")
public class NotificationAudit {

    @Id
    private UUID id;

    @Column(name = "notification_id", nullable = false, unique = true)
    private UUID notificationId;

    @Column(name = "recipient_id", nullable = false)
    private UUID recipientId;

    @Column(name = "source_event_type", nullable = false, length = 80)
    private String sourceEventType;

    @Column(name = "source_event_id", nullable = false, length = 128)
    private String sourceEventId;

    @Column(name = "entity_id", length = 128)
    private String entityId;

    @Column(name = "correlation_id", length = 128)
    private String correlationId;

    @Column(name = "template_version", nullable = false, length = 32)
    private String templateVersion;

    @Column(name = "mandatory", nullable = false)
    private boolean mandatory;

    @Column(name = "dispatched_at", nullable = false, updatable = false)
    private Instant dispatchedAt;

    protected NotificationAudit() {
    }

    public UUID getNotificationId() {
        return notificationId;
    }

    public NotificationAudit(
            UUID notificationId,
            UUID recipientId,
            String sourceEventType,
            String sourceEventId,
            String entityId,
            String correlationId,
            String templateVersion,
            boolean mandatory
    ) {
        this.id = UUID.randomUUID();
        this.notificationId = notificationId;
        this.recipientId = recipientId;
        this.sourceEventType = sourceEventType;
        this.sourceEventId = sourceEventId;
        this.entityId = entityId;
        this.correlationId = correlationId;
        this.templateVersion = templateVersion;
        this.mandatory = mandatory;
    }

    @PrePersist
    void onCreate() {
        if (dispatchedAt == null) {
            dispatchedAt = Instant.now();
        }
    }
}
