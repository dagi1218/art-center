package com.artcenter.identity.api;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Payload for submitting an artist authorization application (ART-25).
 */
public record ArtistApplicationRequest(
        @NotBlank(message = "Artist display name is required.")
        @Size(min = 2, max = 120, message = "Display name must be between 2 and 120 characters.")
        String displayName,

        @Size(max = 120, message = "Location must not exceed 120 characters.")
        String location,

        @NotBlank(message = "Primary medium is required.")
        @Size(min = 2, max = 80, message = "Primary medium must be between 2 and 80 characters.")
        String primaryMedium,

        @Size(max = 500, message = "Website URL must not exceed 500 characters.")
        String websiteUrl,

        @NotBlank(message = "Artist statement is required.")
        @Size(min = 30, max = 2000, message = "Statement must be between 30 and 2000 characters.")
        String statement,

        @NotEmpty(message = "At least one portfolio link or uploaded artwork sample is required.")
        @Size(max = 10, message = "You can submit at most 10 portfolio links.")
        List<@NotBlank(message = "Portfolio URL must not be blank.") @Size(max = 500) String> portfolioUrls,

        @AssertTrue(message = "Authenticity and marketplace declarations must be confirmed.")
        boolean declarationsConfirmed,

        @Size(max = 128, message = "Invitation token is too long.")
        String invitationToken
) {
}
