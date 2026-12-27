package com.artcenter.trust.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "moderation_enforcements")
public class ModerationEnforcement {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "report_id", nullable = false, updatable = false)
    private UUID reportId;

    @Column(name = "moderator_id", nullable = false, updatable = false)
    private UUID moderatorId;

    @Column(nullable = false, updatable = false, length = 40)
    private String action;

    @Column(name = "target_type", nullable = false, updatable = false, length = 40)
    private String targetType;

    @Column(name = "target_id", nullable = false, updatable = false)
    private UUID targetId;

    @Column(nullable = false, updatable = false, length = 1000)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ModerationEnforcement() {
    }

    public ModerationEnforcement(
            UUID reportId,
            UUID moderatorId,
            ModerationAction action,
            ReportTargetType targetType,
            UUID targetId,
            String reason
    ) {
        this.id = UUID.randomUUID();
        this.reportId = reportId;
        this.moderatorId = moderatorId;
        this.action = action.name();
        this.targetType = targetType.name();
        this.targetId = targetId;
        this.reason = reason.trim();
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getReportId() {
        return reportId;
    }

    public UUID getModeratorId() {
        return moderatorId;
    }

    public String getAction() {
        return action;
    }

    public String getTargetType() {
        return targetType;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public String getReason() {
        return reason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}