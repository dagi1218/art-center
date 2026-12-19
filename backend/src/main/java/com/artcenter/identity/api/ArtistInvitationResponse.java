package com.artcenter.identity.api;

import com.artcenter.identity.domain.ArtistInvitation;

import java.time.Instant;
import java.util.UUID;

/**
 * Response payload representing an artist onboarding invitation (ART-26).
 */
public record ArtistInvitationResponse(
        UUID id,
        String token,
        String inviteeEmail,
        UUID invitedById,
        String note,
        String status,
        Instant expiresAt,
        Instant acceptedAt,
        Instant createdAt
) {
    public static ArtistInvitationResponse from(ArtistInvitation invitation) {
        return new ArtistInvitationResponse(
                invitation.getId(),
                invitation.getToken(),
                invitation.getInviteeEmail(),
                invitation.getInvitedById(),
                invitation.getNote(),
                invitation.getStatus().name(),
                invitation.getExpiresAt(),
                invitation.getAcceptedAt(),
                invitation.getCreatedAt()
        );
    }
}
