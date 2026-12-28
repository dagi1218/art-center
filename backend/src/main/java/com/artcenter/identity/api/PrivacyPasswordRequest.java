package com.artcenter.identity.api;

import jakarta.validation.constraints.NotBlank;

/**
 * Password confirmation for a sensitive personal-data request (ART-97).
 */
public record PrivacyPasswordRequest(
        @NotBlank(message = "Password is required.")
        String password
) {
}
