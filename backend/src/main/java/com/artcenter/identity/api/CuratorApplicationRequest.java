package com.artcenter.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Payload matching ART-119 OpenAPI {@code CuratorApplicationRequest} (ART-65).
 */
public record CuratorApplicationRequest(
        @NotBlank(message = "Curatorial biography is required.")
        @Size(min = 30, max = 2000, message = "Curatorial biography must be between 30 and 2000 characters.")
        String curatorialBio,

        @Size(max = 150, message = "Affiliated institution must not exceed 150 characters.")
        String affiliatedInstitution,

        @Size(max = 10, message = "You can attach at most 10 portfolio links.")
        List<String> portfolioUrls,

        @Size(max = 128, message = "Invitation token is invalid.")
        String invitationToken
) {
}
