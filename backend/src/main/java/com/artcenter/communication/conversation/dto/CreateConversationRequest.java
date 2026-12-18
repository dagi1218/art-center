
package com.artcenter.communication.conversation.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateConversationRequest(

        @NotNull(message = "Recipient user ID is required.")
        UUID recipientUserId,

        UUID artworkId

) {
}
