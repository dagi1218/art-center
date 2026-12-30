package com.artcenter.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Enrolls a phone number after Google sign-in when verification is still required.
 */
public record OAuthPhoneRequest(
        @NotBlank(message = "A Google phone-verification ticket is required.")
        @Size(min = 16, message = "The Google phone-verification ticket is invalid.")
        String ticket,

        @NotBlank(message = "Phone number is required.")
        @Pattern(
                regexp = "^\\+[1-9][0-9]{7,14}$",
                message = "Phone number must use international format, for example +251912345678."
        )
        String phoneNumber
) {
}
