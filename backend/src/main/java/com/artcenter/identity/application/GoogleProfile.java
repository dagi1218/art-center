package com.artcenter.identity.application;

/**
 * Validated Google identity claims used to link or create an ArtCenter account.
 */
public record GoogleProfile(
        String subject,
        String email,
        boolean emailVerified,
        String firstName,
        String lastName
) {
}
