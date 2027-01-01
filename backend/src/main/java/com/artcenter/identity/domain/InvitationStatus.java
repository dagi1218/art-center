package com.artcenter.identity.domain;

/**
 * Lifecycle state for artist authorization invitations (ART-26).
 */
public enum InvitationStatus {
    ISSUED,
    ACCEPTED,
    EXPIRED,
    REVOKED
}
