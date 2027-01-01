package com.artcenter.identity.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Payload for requesting a fresh email verification link (ART-14).
 */
public record EmailResendRequest(
        @NotBlank(message = "Email address is required.")
        @Email(message = "Enter a valid email address.")
        String email
) {
}
