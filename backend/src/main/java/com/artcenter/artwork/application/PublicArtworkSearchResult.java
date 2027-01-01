package com.artcenter.artwork.application;

import com.artcenter.artwork.domain.Artwork;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PublicArtworkSearchResult(
        UUID id,
        String title,
        String artistName,
        String medium,
        String category,
        String description,
        String imageUrl,
        BigDecimal priceEtb,
        String availability,
        Instant createdAt,
        Instant updatedAt
) {
    public static PublicArtworkSearchResult from(Artwork artwork) {
        return new PublicArtworkSearchResult(
                artwork.getId(),
                artwork.getTitle(),
                artwork.getArtistName(),
                artwork.getMedium(),
                artwork.getCategory(),
                artwork.getDescription(),
                artwork.getImageUrl(),
                artwork.getPriceEtb(),
                artwork.getCommercialStatus(),
                artwork.getCreatedAt(),
                artwork.getUpdatedAt()
        );
    }
}
