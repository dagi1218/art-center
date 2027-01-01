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

/**
 * Persistent notification record generated from platform domain events (ART-92, FR-NOT-001).
 */
@Entity
@Table(
        name = "notifications",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_notifications_recipient_source",
                        columnNames = {"recipient_id", "source_event_type", "source_event_id"}
                )
        }
)
public class Notification {

    @Id
    private UUID id;

    @Column(name = "recipient_id", nullable = false)
    private UUID recipientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private NotificationCategory category;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(length = 1000)
    private String body;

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

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "is_archived", nullable = false)
    private boolean archived;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Notification() {
    }

    public Notification(
            UUID id,
            UUID recipientId,
            NotificationCategory category,
            String title,
            String body,
            String sourceEventType,
            String sourceEventId,
            String entityId,
            String correlationId,
            String templateVersion,
            boolean mandatory
    ) {
        this.id = id;
        this.recipientId = recipientId;
        this.category = category;
        this.title = title;
        this.body = body;
        this.sourceEventType = sourceEventType;
        this.sourceEventId = sourceEventId;
        this.entityId = entityId;
        this.correlationId = correlationId;
        this.templateVersion = templateVersion;
        this.mandatory = mandatory;
        this.read = false;
        this.archived = false;
    }

    public Notification(
            UUID id,
            UUID recipientId,
            NotificationCategory category,
            String title,
            String body,
            String sourceEventType,
            String sourceEventId
    ) {
        this(id, recipientId, category, title, body, sourceEventType, sourceEventId,
                null, null, "1", false);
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

    public UUID getRecipientId() {
        return recipientId;
    }

    public NotificationCategory getCategory() {
        return category;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public String getSourceEventType() {
        return sourceEventType;
    }

    public String getSourceEventId() {
        return sourceEventId;
    }

    public String getEntityId() {
        return entityId;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public String getTemplateVersion() {
        return templateVersion;
    }

    public boolean isMandatory() {
        return mandatory;
    }

    public boolean isRead() {
        return read;
    }

    public boolean isArchived() {
        return archived;
    }

    public Instant getReadAt() {
        return readAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void markRead(Instant now) {
        if (!this.read) {
            this.read = true;
            this.readAt = now;
        }
    }

    public void archive() {
        this.archived = true;
    }

    public void unarchive() {
        this.archived = false;
    }

    public void softDelete(Instant now) {
        if (this.deletedAt == null) {
            this.deletedAt = now;
        }
    }
}
