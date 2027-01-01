package com.artcenter.artwork.application;

import com.artcenter.artwork.domain.Artwork;

import java.time.Instant;
import java.util.UUID;

public record PublicArtworkActivityResult(
        UUID artworkId,
        UUID artistId,
        String artistName,
        String title,
        String imageUrl,
        Instant occurredAt
) {
    public static PublicArtworkActivityResult from(Artwork artwork) {
        return new PublicArtworkActivityResult(
                artwork.getId(),
                artwork.getArtistId(),
                artwork.getArtistName(),
                artwork.getTitle(),
                artwork.getImageUrl(),
                artwork.getUpdatedAt()
        );
    }
}
