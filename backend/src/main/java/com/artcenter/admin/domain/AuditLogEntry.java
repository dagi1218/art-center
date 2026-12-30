package com.artcenter.admin.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable audit trail entry matching V1__init.sql audit_logs table (ART-99).
 */
@Entity
@Table(name = "audit_logs")
public class AuditLogEntry {

    @Id
    private UUID id;

    @Column(name = "actor_id", updatable = false)
    private UUID actorId;

    @Column(nullable = false, updatable = false, length = 100)
    private String action;

    @Column(name = "target_type", nullable = false, updatable = false, length = 64)
    private String targetType;

    @Column(name = "target_id", nullable = false, updatable = false, length = 128)
    private String targetId;

    @Column(name = "previous_state", updatable = false, columnDefinition = "TEXT")
    private String previousState;

    @Column(name = "new_state", updatable = false, columnDefinition = "TEXT")
    private String newState;

    @Column(updatable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AuditLogEntry() {
    }

    public AuditLogEntry(
            UUID id,
            UUID actorId,
            String action,
            String targetType,
            String targetId,
            String previousState,
            String newState,
            String reason
    ) {
        this.id = id;
        this.actorId = actorId;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.previousState = previousState;
        this.newState = newState;
        this.reason = reason;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getAction() {
        return action;
    }

    public String getTargetType() {
        return targetType;
    }

    public String getTargetId() {
        return targetId;
    }

    public String getPreviousState() {
        return previousState;
    }

    public String getNewState() {
        return newState;
    }

    public String getReason() {
        return reason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
