package com.artcenter.discovery.application;

import java.time.Instant;
import java.util.List;

/**
 * Command payload for trending and popularity scoring via FastAPI.
 */
public record EngagementScoringCommand(
        List<Candidate> candidates,
        List<Event> events,
        Instant asOf,
        int limit
) {
    public record Candidate(
            String artworkId,
            Boolean isVisible,
            Boolean isEligible,
            Boolean isPublic
    ) {
    }

    public record Event(
            String artworkId,
            String eventType,
            String eventId,
            String userId,
            Instant occurredAt,
            boolean isBot
    ) {
    }
}
