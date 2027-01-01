package com.artcenter.identity.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain event published when an artist authorization application enters PENDING review (ART-25 -> ART-11).
 */
public record ArtistApplicationSubmittedEvent(
        UUID applicationId,
        UUID applicantId,
        String applicantEmail,
        String displayName,
        Instant submittedAt
) {
}
