package com.artcenter.identity.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Published after a curator authorization application is submitted (ART-65).
 */
public record CuratorApplicationSubmittedEvent(
        UUID applicationId,
        UUID applicantId,
        String applicantEmail,
        Instant submittedAt
) {
}
