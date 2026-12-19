package com.artcenter.identity.application;

import java.util.Set;
import java.util.UUID;

/**
 * Minimal read-only snapshot of the authenticated ArtCenter user for intra-module and cross-module use.
 */
public record AuthenticatedUserSummary(
        UUID id,
        String email,
        boolean emailVerified,
        boolean phoneVerified,
        String accountStatus,
        Set<String> activeRoles
) {
    public boolean isContactVerified() {
        return emailVerified && phoneVerified;
    }

    public boolean hasRole(String roleType) {
        return activeRoles.contains(roleType);
    }
}
