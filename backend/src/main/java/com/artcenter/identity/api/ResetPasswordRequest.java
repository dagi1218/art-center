package com.artcenter.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Consumes a single-use recovery token and replaces the account password.
 */
public record ResetPasswordRequest(
        @NotBlank(message = "Reset token is required.")
        String token,

        @NotBlank(message = "Password is required.")
        @Size(min = 10, max = 128, message = "Password must contain 10 to 128 characters.")
        String newPassword
) {
}
