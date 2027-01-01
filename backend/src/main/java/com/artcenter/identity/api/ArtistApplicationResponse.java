package com.artcenter.identity.api;

import com.artcenter.identity.domain.ArtistApplication;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Response representation of an artist authorization application (ART-25).
 */
public record ArtistApplicationResponse(
        UUID id,
        UUID applicantId,
        String status,
        String displayName,
        String location,
        String primaryMedium,
        String websiteUrl,
        List<String> portfolioUrls,
        String statement,
        String reviewerNote,
        Instant submittedAt,
        Instant reviewedAt
) {
    public static ArtistApplicationResponse from(ArtistApplication app) {
        return new ArtistApplicationResponse(
                app.getId(),
                app.getApplicantId(),
                app.getStatus().name(),
                app.getDisplayName(),
                app.getLocation(),
                app.getPrimaryMedium(),
                app.getWebsiteUrl(),
                app.getPortfolioUrls(),
                app.getStatement(),
                app.getReviewerNote(),
                app.getSubmittedAt(),
                app.getReviewedAt()
        );
    }
}
