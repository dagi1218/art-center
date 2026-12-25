package com.artcenter.identity.api;

import com.artcenter.identity.domain.CuratorApplication;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Projection of a curator authorization application (ART-65).
 */
public record CuratorApplicationResponse(
        UUID id,
        UUID applicantId,
        String status,
        String curatorialBio,
        String affiliatedInstitution,
        List<String> portfolioUrls,
        String invitationToken,
        String reviewerNote,
        Instant submittedAt,
        Instant reviewedAt
) {
    public static CuratorApplicationResponse from(CuratorApplication app) {
        return new CuratorApplicationResponse(
                app.getId(),
                app.getApplicantId(),
                app.getStatus().name(),
                app.getCuratorialBio(),
                app.getAffiliatedInstitution(),
                app.getPortfolioUrls(),
                app.getInvitationToken(),
                app.getReviewerNote(),
                app.getSubmittedAt(),
                app.getReviewedAt()
        );
    }
}
