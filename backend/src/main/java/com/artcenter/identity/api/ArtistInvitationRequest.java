package com.artcenter.identity.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for issuing an artist onboarding invitation (ART-26).
 */
public record ArtistInvitationRequest(
        @NotBlank(message = "Invitee email address is required.")
        @Email(message = "Provide a valid email address.")
        @Size(max = 255, message = "Email address must not exceed 255 characters.")
        String inviteeEmail,

        @Size(max = 500, message = "Invitation note must not exceed 500 characters.")
        String note
) {
}
