package com.artcenter.identity.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain event published when an admin or curator issues an artist invitation (ART-26 -> ART-11).
 */
public record ArtistInvitationIssuedEvent(
        UUID invitationId,
        UUID invitedById,
        String inviteeEmail,
        Instant expiresAt
) {
}
