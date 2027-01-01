package com.artcenter.identity.infrastructure;

import java.time.OffsetDateTime;

public interface ArtistProfileSearchProjection {
    String getId();

    String getDisplayName();

    String getHeadline();

    String getPrimaryMedium();

    String getBio();

    String getLocation();

    OffsetDateTime getCreatedAt();

    OffsetDateTime getUpdatedAt();
}
