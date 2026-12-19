package com.artcenter.identity.application;

import java.util.Optional;

/**
 * Port isolating caller identity resolution from authentication transport details (ART-1).
 */
public interface CurrentUserPort {
    AuthenticatedUserSummary requireCurrentUser();

    Optional<AuthenticatedUserSummary> findCurrentUser();
}
