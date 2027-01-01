package com.artcenter.identity.application;

import java.util.Optional;
import java.util.UUID;

/**
 * Cross-module read port exposing an approved artist's public display name (ART-2 / ART-3).
 */
public interface ArtistDisplayNamePort {
    Optional<String> findApprovedDisplayName(UUID userId);
}