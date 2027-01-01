package com.artcenter.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload for creating or updating permitted fields of an institutional profile (ART-67, FR-GOV-003).
 */
public record InstitutionRequest(
        @NotBlank(message = "Institution name is required.")
        @Size(min = 2, max = 150, message = "Institution name must be between 2 and 150 characters.")
        String name,

        @Size(max = 40, message = "Institution type must not exceed 40 characters.")
        String institutionType,

        @NotBlank(message = "Institution location is required.")
        @Size(min = 2, max = 150, message = "Location must be between 2 and 150 characters.")
        String location,

        @NotBlank(message = "Institution description is required.")
        @Size(min = 20, max = 2000, message = "Description must be between 20 and 2000 characters.")
        String description,

        @Size(max = 500, message = "Website URL must not exceed 500 characters.")
        String websiteUrl
) {
}
