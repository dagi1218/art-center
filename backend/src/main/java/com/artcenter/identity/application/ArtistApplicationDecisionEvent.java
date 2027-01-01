package com.artcenter.identity.application;

import com.artcenter.identity.domain.ApplicationStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Published after an admin approves or rejects an artist application (ART-28).
 */
public record ArtistApplicationDecisionEvent(
        UUID applicationId,
        UUID applicantId,
        UUID reviewerId,
        String displayName,
        ApplicationStatus decision,
        String note,
        Instant reviewedAt
) {
}
