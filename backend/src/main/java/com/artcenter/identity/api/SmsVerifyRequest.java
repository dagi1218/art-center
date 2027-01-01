package com.artcenter.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * SMS OTP verification payload defined by the ART-119 OpenAPI contract.
 */
public record SmsVerifyRequest(
        @NotBlank(message = "Phone number is required.")
        @Pattern(
                regexp = "^\\+[1-9][0-9]{7,14}$",
                message = "Phone number must use international format, for example +251912345678."
        )
        String phoneNumber,

        @NotBlank(message = "Verification code is required.")
        @Size(min = 6, max = 6, message = "Verification code must be 6 characters.")
        String code
) {
}
