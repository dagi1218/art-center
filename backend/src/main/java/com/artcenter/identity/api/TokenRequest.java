package com.artcenter.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Email-verification token payload defined by the ART-119 OpenAPI contract.
 */
public record TokenRequest(
        @NotBlank(message = "Verification token is required.")
        @Size(min = 16, message = "Verification token is invalid.")
        String token
) {
}
