package com.artcenter.identity.application;

import java.util.UUID;

/**
 * Cross-module read port exposing whether an artist is approved, active,
 * and accepting custom commissions (FR-COM-003, ART-116).
 */
public interface ArtistCommissionEligibilityPort {

    enum CommissionEligibility {
        ELIGIBLE,
        NOT_APPROVED,
        ROLE_INACTIVE,
        NOT_ACCEPTING_COMMISSIONS
    }

    CommissionEligibility checkEligibility(UUID artistId);
}
