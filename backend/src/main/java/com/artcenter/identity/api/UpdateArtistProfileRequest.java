package com.artcenter.identity.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * Partial update payload for an approved artist's professional profile and optional commission rates (ART-116).
 */
public record UpdateArtistProfileRequest(
        @Size(min = 2, max = 120, message = "Display name must be between 2 and 120 characters.")
        String displayName,

        @Size(max = 160, message = "Headline must not exceed 160 characters.")
        String headline,

        @Size(max = 2000, message = "Bio must not exceed 2000 characters.")
        String bio,

        @Size(max = 120, message = "Location must not exceed 120 characters.")
        String location,

        @Size(max = 80, message = "Primary medium must not exceed 80 characters.")
        String primaryMedium,

        @Size(max = 500, message = "Website URL must not exceed 500 characters.")
        String websiteUrl,

        @Size(max = 10, message = "At most 10 social links are supported.")
        List<@Size(max = 500) String> socialLinks,

        @Size(max = 12, message = "At most 12 portfolio URLs are supported.")
        List<@Size(max = 500) String> portfolioUrls,

        Boolean openForCommissions,

        @DecimalMin(value = "0.0", inclusive = true, message = "Starting commission rate cannot be negative.")
        BigDecimal startingCommissionEtb,

        Boolean clearStartingCommission,

        @Size(max = 1000, message = "Commission notes must not exceed 1000 characters.")
        String commissionRatesNote,

        @Size(max = 20, message = "At most 20 commission rate entries are supported.")
        List<@Valid CommissionRateDto> commissionRates,

        @Pattern(regexp = "PUBLIC|PRIVATE", message = "Visibility must be PUBLIC or PRIVATE.")
        String visibility
) {
}
