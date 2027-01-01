package com.artcenter.identity.api;

import com.artcenter.identity.domain.CuratorProfile;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CuratorProfileResponse(
        UUID userId,
        String curatorialBio,
        String affiliatedInstitution,
        List<String> portfolioUrls,
        List<ProfessionalCredentialBadgeResponse> badges,
        Instant authorizedAt,
        Instant updatedAt
) {
    public static CuratorProfileResponse from(CuratorProfile profile) {
        return from(profile, List.of());
    }

    public static CuratorProfileResponse from(
            CuratorProfile profile,
            List<ProfessionalCredentialBadgeResponse> badges
    ) {
        return new CuratorProfileResponse(
                profile.getUserId(),
                profile.getCuratorialBio(),
                profile.getAffiliatedInstitution(),
                profile.getPortfolioUrls(),
                badges,
                profile.getAuthorizedAt(),
                profile.getUpdatedAt()
        );
    }
}
