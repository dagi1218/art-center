package com.artcenter.identity.application;

/**
 * Port isolating caller identity resolution from authentication transport details (ART-1).
 */
public interface CurrentUserPort {
    AuthenticatedUserSummary requireCurrentUser();
}
