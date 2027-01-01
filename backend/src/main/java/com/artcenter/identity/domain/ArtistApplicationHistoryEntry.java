package com.artcenter.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable lifecycle and decision history entry for an artist application (ART-28, ART-29, ART-30).
 */
@Entity
@Table(name = "artist_application_history")
public class ArtistApplicationHistoryEntry {

    @Id
    private UUID id;

    @Column(name = "application_id", nullable = false, updatable = false)
    private UUID applicationId;

    @Column(name = "actor_id", updatable = false)
    private UUID actorId;

    @Column(nullable = false, length = 40, updatable = false)
    private String action;

    @Column(name = "previous_status", length = 32, updatable = false)
    private String previousStatus;

    @Column(name = "new_status", nullable = false, length = 32, updatable = false)
    private String newStatus;

    @Column(columnDefinition = "TEXT", updatable = false)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ArtistApplicationHistoryEntry() {
    }

    public ArtistApplicationHistoryEntry(
            UUID id,
            UUID applicationId,
            UUID actorId,
            String action,
            String previousStatus,
            String newStatus,
            String note
    ) {
        this.id = id;
        this.applicationId = applicationId;
        this.actorId = actorId;
        this.action = action;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.note = note;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getApplicationId() {
        return applicationId;
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getAction() {
        return action;
    }

    public String getPreviousStatus() {
        return previousStatus;
    }

    public String getNewStatus() {
        return newStatus;
    }

    public String getNote() {
        return note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
