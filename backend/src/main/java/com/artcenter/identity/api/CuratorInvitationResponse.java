package com.artcenter.identity.api;

import com.artcenter.identity.domain.CuratorInvitation;

import java.time.Instant;
import java.util.UUID;

/**
 * Response projection for curator onboarding invitations (ART-65).
 */
public record CuratorInvitationResponse(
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
    public static CuratorInvitationResponse from(CuratorInvitation inv) {
        return new CuratorInvitationResponse(
                inv.getId(),
                inv.getToken(),
                inv.getInviteeEmail(),
                inv.getInvitedById(),
                inv.getNote(),
                inv.getStatus().name(),
                inv.getExpiresAt(),
                inv.getAcceptedAt(),
                inv.getCreatedAt()
        );
    }
}
