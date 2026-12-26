package com.artcenter.identity.application;

import java.util.Optional;
import java.util.UUID;

/**
 * Read-only port exposing user lookups across module boundaries.
 */
public interface UserLookupPort {

    boolean existsById(UUID userId);

    Optional<UUID> findUserIdByEmail(String email);

    /**
     * Checks whether the user has an active account and active ARTIST role.
     */
    boolean isEligibleArtist(UUID userId);
}