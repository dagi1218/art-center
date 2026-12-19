package com.artcenter.identity.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain event published when an intended user accepts an artist onboarding invitation (ART-26).
 */
public record ArtistInvitationAcceptedEvent(
        UUID invitationId,
        UUID acceptedByUserId,
        String inviteeEmail,
        Instant acceptedAt
) {
}
