package com.artcenter.identity.infrastructure;

import java.time.Instant;


public interface ArtistProfileSearchProjection {
    String getId();

    String getDisplayName();

    String getHeadline();

    String getPrimaryMedium();

    String getBio();

    String getLocation();
    
    Instant getCreatedAt();

    Instant getUpdatedAt();
}
