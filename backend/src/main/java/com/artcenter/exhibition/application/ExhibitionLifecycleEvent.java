package com.artcenter.exhibition.application;

import com.artcenter.communication.application.LifecycleNotificationType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Cross-module event contract. ART-6 supplies only eligible recipient IDs; private
 * submissions, curator notes, and unpublished decisions are intentionally not fields.
 */
public record ExhibitionLifecycleEvent(
        UUID eventId,
        UUID exhibitionId,
        LifecycleNotificationType type,
        List<UUID> recipientIds,
        Instant occurredAt,
        String correlationId
) {
    public ExhibitionLifecycleEvent {
        recipientIds = recipientIds == null ? List.of() : List.copyOf(recipientIds);
    }
}
