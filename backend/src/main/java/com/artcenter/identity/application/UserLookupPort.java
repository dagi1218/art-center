package com.artcenter.identity.application;

import java.util.UUID;

/**
 * Read-only port exposing user existence checks across module boundaries without
 * leaking identity repositories (used by communication, artwork, and sales modules).
 */
public interface UserLookupPort {
    boolean existsById(UUID userId);
}
