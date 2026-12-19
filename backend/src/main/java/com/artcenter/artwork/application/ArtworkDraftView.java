package com.artcenter.artwork.application;

import com.artcenter.artwork.domain.Artwork;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Public read projection for private artwork drafts exposed across module boundaries (ART-27).
 */
public record ArtworkDraftView(
        UUID id,
        String title,
        UUID artistId,
        String artistName,
        String imageUrl,
        String medium,
        String dimensions,
        int year,
        BigDecimal priceEtb,
        String status,
        String category,
        String description,
        String lifecycleState,
        String visibility,
        boolean authenticityConfirmed,
        Instant createdAt,
        Instant updatedAt
) {
    public static ArtworkDraftView from(Artwork artwork) {
        return new ArtworkDraftView(
                artwork.getId(),
                artwork.getTitle(),
                artwork.getArtistId(),
                artwork.getArtistName(),
                artwork.getImageUrl(),
                artwork.getMedium(),
                artwork.getDimensions(),
                artwork.getYearCreated(),
                artwork.getPriceEtb(),
                artwork.getCommercialStatus(),
                artwork.getCategory(),
                artwork.getDescription(),
                artwork.getLifecycleState().name(),
                artwork.getVisibility().name(),
                artwork.isAuthenticityConfirmed(),
                artwork.getCreatedAt(),
                artwork.getUpdatedAt()
        );
    }
}
