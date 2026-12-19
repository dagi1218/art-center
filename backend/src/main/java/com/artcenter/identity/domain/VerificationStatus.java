package com.artcenter.identity.domain;

/**
 * Institutional verification lifecycle status (ART-67, ART-68, FR-GOV-003).
 */
public enum VerificationStatus {
    UNVERIFIED,
    PENDING,
    VERIFIED,
    REVOKED
}
