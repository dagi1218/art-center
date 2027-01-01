package com.artcenter.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * SMS OTP dispatch payload defined by the ART-119 OpenAPI contract.
 */
public record SmsSendRequest(
        @NotBlank(message = "Phone number is required.")
        @Pattern(
                regexp = "^\\+[1-9][0-9]{7,14}$",
                message = "Phone number must use international format, for example +251912345678."
        )
        String phoneNumber
) {
}
