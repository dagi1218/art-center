package com.artcenter.identity.application;

import java.util.UUID;

/**
 * Minimal verified contact snapshot for communication notifications.
 */
public record NotificationRecipient(
        UUID id,
        String email,
        String firstName,
        String lastName,
        boolean emailVerified
) {
}
