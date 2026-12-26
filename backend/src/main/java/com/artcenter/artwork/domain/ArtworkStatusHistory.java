package com.artcenter.artwork.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "artwork_status_history")
public class ArtworkStatusHistory {
    @Id private UUID id;
    @Column(name = "artwork_id", nullable = false) private UUID artworkId;
    @Column(name = "dimension_name", nullable = false, length = 32) private String dimension;
    @Column(name = "previous_value", length = 2500) private String previousValue;
    @Column(name = "new_value", nullable = false, length = 2500) private String newValue;
    @Column(name = "actor_id", nullable = false) private UUID actorId;
    @Column(length = 1000) private String reason;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;

    protected ArtworkStatusHistory() { }
    public ArtworkStatusHistory(UUID artworkId, String dimension, String previousValue,
                                String newValue, UUID actorId, String reason) {
        this.id = UUID.randomUUID();
        this.artworkId = artworkId;
        this.dimension = dimension;
        this.previousValue = previousValue;
        this.newValue = newValue;
        this.actorId = actorId;
        this.reason = reason;
    }
    @PrePersist void onCreate() { createdAt = Instant.now(); }
    public UUID getId() { return id; }
    public UUID getArtworkId() { return artworkId; }
    public String getDimension() { return dimension; }
    public String getPreviousValue() { return previousValue; }
    public String getNewValue() { return newValue; }
    public UUID getActorId() { return actorId; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
