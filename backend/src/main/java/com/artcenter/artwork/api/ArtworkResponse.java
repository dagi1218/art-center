package com.artcenter.artwork.api;

import com.artcenter.artwork.domain.Artwork;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Response for artwork records created through the artwork API (ART-3); superset of ArtworkDetail.
 */
public record ArtworkResponse(
        UUID id,
        UUID artistId,
        String artistName,
        String title,
        String imageUrl,
        String medium,
        String dimensions,
        int year,
        BigDecimal priceEtb,
        String status,
        String category,
        String description,
        LocalDate creationDate,
        List<String> tags,
        String lifecycleState,
        String visibility,
        boolean authenticityConfirmed,
        Instant createdAt,
        Instant updatedAt
) {
    public static ArtworkResponse from(Artwork artwork) {
        return new ArtworkResponse(
                artwork.getId(),
                artwork.getArtistId(),
                artwork.getArtistName(),
                artwork.getTitle(),
                artwork.getImageUrl(),
                artwork.getMedium(),
                artwork.getDimensions(),
                artwork.getYearCreated(),
                artwork.getPriceEtb(),
                artwork.getCommercialStatus(),
                artwork.getCategory(),
                artwork.getDescription(),
                artwork.getCreationDate(),
                artwork.getTags().stream().sorted().toList(),
                artwork.getLifecycleState().name(),
                artwork.getVisibility().name(),
                artwork.isAuthenticityConfirmed(),
                artwork.getCreatedAt(),
                artwork.getUpdatedAt()
        );
    }
}