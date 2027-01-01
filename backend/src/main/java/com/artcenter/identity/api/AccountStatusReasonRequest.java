package com.artcenter.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Administrative reason for suspending or reinstating an account (ART-21).
 */
public record AccountStatusReasonRequest(
        @NotBlank(message = "A reason is required.")
        @Size(max = 1000, message = "Reason must not exceed 1000 characters.")
        String reason
) {
}
