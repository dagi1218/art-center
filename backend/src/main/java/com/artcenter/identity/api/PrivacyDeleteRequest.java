package com.artcenter.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Distinguishes account deletion from anonymization and re-checks owner authority (ART-22).
 */
public record PrivacyDeleteRequest(
        @NotBlank(message = "Operation is required.")
        @Pattern(regexp = "DELETION|ANONYMIZATION", message = "Operation must be DELETION or ANONYMIZATION.")
        String operation,

        @NotBlank(message = "Password is required.")
        String password
) {
}
