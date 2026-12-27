package com.artcenter.sales.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "artwork_reservations")
public class ArtworkReservation {
    @Id private UUID id;
    @Column(name = "artwork_id", nullable = false) private UUID artworkId;
    @Column(name = "buyer_id", nullable = false) private UUID buyerId;
    @Column(name = "actor_id", nullable = false) private UUID actorId;
    @Column(nullable = false, length = 500) private String reason;
    @Column(nullable = false, length = 24) private String status;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "released_at") private Instant releasedAt;
    @Column(name = "release_reason", length = 500) private String releaseReason;

    protected ArtworkReservation() { }

    public static ArtworkReservation create(UUID id, UUID artworkId, UUID buyerId, UUID actorId, String reason) {
        ArtworkReservation reservation = new ArtworkReservation();
        reservation.id = id;
        reservation.artworkId = artworkId;
        reservation.buyerId = buyerId;
        reservation.actorId = actorId;
        reservation.reason = reason;
        reservation.status = "ACTIVE";
        reservation.createdAt = Instant.now();
        return reservation;
    }

    public void release(String outcome, boolean sold) {
        this.status = sold ? "COMPLETED" : "RELEASED";
        this.releasedAt = Instant.now();
        this.releaseReason = outcome;
    }

    public UUID getId() { return id; }
    public UUID getArtworkId() { return artworkId; }
    public UUID getBuyerId() { return buyerId; }
    public UUID getActorId() { return actorId; }
    public String getReason() { return reason; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReleasedAt() { return releasedAt; }
    public String getReleaseReason() { return releaseReason; }
}
