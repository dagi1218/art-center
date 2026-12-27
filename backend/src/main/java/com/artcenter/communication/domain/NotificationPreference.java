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
        name = "notification_preferences",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_notification_preferences_recipient_category",
                columnNames = {"recipient_id", "category"}
        )
)
public class NotificationPreference {

    @Id
    private UUID id;

    @Column(name = "recipient_id", nullable = false)
    private UUID recipientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private NotificationCategory category;

    @Column(name = "in_app_enabled", nullable = false)
    private boolean inAppEnabled;

    @Column(name = "email_enabled", nullable = false)
    private boolean emailEnabled;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationPreference() {
    }

    public NotificationPreference(UUID recipientId, NotificationCategory category) {
        this.id = UUID.randomUUID();
        this.recipientId = recipientId;
        this.category = category;
        this.inAppEnabled = true;
        this.emailEnabled = true;
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (updatedAt == null) {
            updatedAt = Instant.now();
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

    public boolean isInAppEnabled() {
        return inAppEnabled || category.isEssential();
    }

    public boolean isEmailEnabled() {
        return emailEnabled;
    }

    public void update(boolean inAppEnabled, boolean emailEnabled) {
        this.inAppEnabled = category.isEssential() || inAppEnabled;
        this.emailEnabled = emailEnabled;
        this.updatedAt = Instant.now();
    }
}
