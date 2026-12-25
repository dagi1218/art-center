package com.artcenter.identity.api;

import com.artcenter.identity.domain.ArtistApplicationHistoryEntry;

import java.time.Instant;
import java.util.UUID;

/**
 * Safe projection of an immutable artist application history entry (ART-28, ART-29, ART-30).
 */
public record ArtistApplicationHistoryResponse(
        UUID id,
        UUID applicationId,
        UUID actorId,
        String action,
        String previousStatus,
        String newStatus,
        String note,
        Instant createdAt
) {
    public static ArtistApplicationHistoryResponse from(ArtistApplicationHistoryEntry entry) {
        return new ArtistApplicationHistoryResponse(
                entry.getId(),
                entry.getApplicationId(),
                entry.getActorId(),
                entry.getAction(),
                entry.getPreviousStatus(),
                entry.getNewStatus(),
                entry.getNote(),
                entry.getCreatedAt()
        );
    }
}
