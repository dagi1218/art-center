package com.artcenter.identity.api;

import com.artcenter.identity.domain.ArtistProfile;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Public artist professional profile response (ART-116).
 * Matches OpenAPI ArtistPublicProfile contract and strictly omits private contact details (email, phoneNumber).
 */
public record ArtistPublicProfileResponse(
        UUID artistId,
        String displayName,
        String headline,
        String primaryMedium,
        String bio,
        String location,
        String websiteUrl,
        List<String> socialLinks,
        List<String> portfolioUrls,
        boolean verifiedArtist,
        List<ProfessionalCredentialBadgeResponse> badges,
        boolean openForCommissions,
        BigDecimal startingCommissionEtb,
        String commissionRatesNote,
        List<CommissionRateDto> commissionRates,
        String commissionRatesDisclaimer,
        String visibility,
        Double averageRating,
        Instant updatedAt
) {
    public static final String RATES_DISCLAIMER =
            "Displayed commission rates are informational starting points only, not binding offers. "
                    + "Final price and terms are established through the commission proposal workflow.";

    public static ArtistPublicProfileResponse from(ArtistProfile profile, List<ProfessionalCredentialBadgeResponse> badges) {
        return new ArtistPublicProfileResponse(
                profile.getUserId(),
                profile.getDisplayName(),
                profile.getHeadline(),
                profile.getPrimaryMedium(),
                profile.getBio(),
                profile.getLocation(),
                profile.getWebsiteUrl(),
                profile.getSocialLinks(),
                profile.getPortfolioUrls(),
                badges.stream().anyMatch(badge -> badge.category().equals("ARTIST")),
                List.copyOf(badges),
                profile.isOpenForCommissions(),
                profile.getStartingCommissionEtb(),
                profile.getCommissionRatesNote(),
                profile.getCommissionRates().stream().map(CommissionRateDto::from).toList(),
                RATES_DISCLAIMER,
                profile.getVisibility(),
                null,
                profile.getUpdatedAt()
        );
    }

    public static ArtistPublicProfileResponse from(ArtistProfile profile, boolean verifiedArtist) {
        List<ProfessionalCredentialBadgeResponse> badges=verifiedArtist?List.of(new ProfessionalCredentialBadgeResponse(
                "ARTIST","Verified Artist","APPROVED",ProfessionalCredentialBadgeResponse.SCOPE)):List.of();
        return from(profile,badges);
    }
}
