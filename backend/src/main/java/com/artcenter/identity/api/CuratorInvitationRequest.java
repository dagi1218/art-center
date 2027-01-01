package com.artcenter.identity.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload for an administrator inviting a prospective curator (ART-65).
 */
public record CuratorInvitationRequest(
        @NotBlank(message = "Invitee email is required.")
        @Email(message = "Enter a valid email address.")
        String inviteeEmail,

        @Size(max = 500, message = "Invitation note must not exceed 500 characters.")
        String note
) {
}
