package com.artcenter.sales.api;
import com.artcenter.sales.domain.ArtworkReservation;
import java.time.Instant;
import java.util.UUID;
public record ArtworkReservationResponse(UUID id, UUID artworkId, UUID buyerId, UUID actorId, String reason, String status, Instant createdAt, Instant releasedAt, String releaseReason) {
    public static ArtworkReservationResponse from(ArtworkReservation r) { return new ArtworkReservationResponse(r.getId(), r.getArtworkId(), r.getBuyerId(), r.getActorId(), r.getReason(), r.getStatus(), r.getCreatedAt(), r.getReleasedAt(), r.getReleaseReason()); }
}
