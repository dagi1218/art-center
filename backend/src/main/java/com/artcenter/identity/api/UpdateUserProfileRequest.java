package com.artcenter.identity.api;

import jakarta.validation.constraints.Size;

/**
 * Partial update of the caller's basic account profile. Omitted fields stay unchanged.
 */
public record UpdateUserProfileRequest(
        @Size(min = 1, max = 100, message = "First name must contain 1 to 100 characters.")
        String firstName,

        @Size(min = 1, max = 100, message = "Last name must contain 1 to 100 characters.")
        String lastName,

        @Size(max = 500, message = "Bio must not exceed 500 characters.")
        String bio
) {
}
