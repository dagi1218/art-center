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
        String authenticityDeclaration,
        String authenticityDeclarationSource,
        String authenticityEvidenceUrl,
        String auctionParticipationStatus,
        String portfolioVisibility,
        String saleAvailabilityStatus,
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
                artwork.getAuthenticityDeclaration(),
                "ARTIST_PROVIDED_NOT_INDEPENDENTLY_VERIFIED",
                artwork.getAuthenticityEvidenceUrl(),
                artwork.getAuctionParticipationStatus().name(),
                artwork.getVisibility().name(),
                artwork.getCommercialStatus(),
                artwork.getCreatedAt(),
                artwork.getUpdatedAt()
        );
    }

    public ArtworkResponse(UUID id, UUID artistId, String artistName, String title, String imageUrl,
                           String medium, String dimensions, int year, BigDecimal priceEtb, String status,
                           String category, String description, LocalDate creationDate, List<String> tags,
                           String lifecycleState, String visibility, boolean authenticityConfirmed,
                           Instant createdAt, Instant updatedAt) {
        this(id, artistId, artistName, title, imageUrl, medium, dimensions, year, priceEtb, status,
                category, description, creationDate, tags, lifecycleState, visibility, authenticityConfirmed,
                null, "ARTIST_PROVIDED_NOT_INDEPENDENTLY_VERIFIED", null, "NOT_SUBMITTED", visibility,
                status, createdAt, updatedAt);
    }
}
