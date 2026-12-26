package com.artcenter.identity.application;

import java.util.Optional;
import java.util.UUID;

/**
 * Read-only port exposing user lookups across module boundaries without
 * leaking identity repositories (used by communication, artwork, and sales modules).
 */
public interface UserLookupPort {
    boolean existsById(UUID userId);

    Optional<UUID> findUserIdByEmail(String email);

    Optional<NotificationRecipient> findNotificationRecipient(UUID userId);
}
