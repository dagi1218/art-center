package com.artcenter.common.ports;

import java.util.UUID;

public interface ArtworkModerationPort {
    void restrictArtwork(UUID artworkId, UUID reportId);
}