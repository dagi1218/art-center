package com.artcenter.identity.application;

import java.time.Instant;
import java.util.UUID;

public record ArtistProfileSearchResult(
        UUID id,
        String displayName,
        String headline,
        String primaryMedium,
        String bio,
        String location,
        Instant createdAt,
        Instant updatedAt
) {
}
