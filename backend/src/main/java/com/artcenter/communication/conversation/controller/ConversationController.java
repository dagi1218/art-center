
package com.artcenter.communication.conversation.controller;

import com.artcenter.communication.conversation.dto.ConversationSummary;
import com.artcenter.communication.conversation.dto.CreateConversationRequest;
import com.artcenter.communication.conversation.service.ConversationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/conversations")
public class ConversationController {

    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @PostMapping
    public ResponseEntity<ConversationSummary> startConversation(
            @Valid @RequestBody CreateConversationRequest request
    ) {
        UUID senderId = getAuthenticatedUserId();

        ConversationSummary response =
                conversationService.startConversation(
                        senderId,
                        request.recipientUserId(),
                        request.artworkId()
                );

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<ConversationSummary>> getConversations() {
        UUID userId = getAuthenticatedUserId();

        return ResponseEntity.ok(
                conversationService.getConversations(userId)
        );
    }

    @GetMapping("/archived")
    public ResponseEntity<List<ConversationSummary>> getArchivedConversations() {
        UUID userId = getAuthenticatedUserId();

        return ResponseEntity.ok(
                conversationService.getArchivedConversations(userId)
        );
    }

    @PatchMapping("/{conversationId}/archive")
    public ResponseEntity<Void> archiveConversation(
            @PathVariable UUID conversationId
    ) {
        UUID userId = getAuthenticatedUserId();
        conversationService.archiveConversation(userId, conversationId);

        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{conversationId}/unarchive")
    public ResponseEntity<Void> unarchiveConversation(
            @PathVariable UUID conversationId
    ) {
        UUID userId = getAuthenticatedUserId();
        conversationService.unarchiveConversation(userId, conversationId);

        return ResponseEntity.noContent().build();
    }

    private UUID getAuthenticatedUserId() {
        Authentication authentication =
                org.springframework.security.core.context.SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication.getName() == null
                || authentication.getName().isBlank()
                || "anonymousUser".equals(authentication.getName())) {

            throw new AccessDeniedException(
                    "Authentication is required."
            );
        }

        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException exception) {
            throw new AccessDeniedException(
                    "Authenticated user identity is not a valid UUID."
            );
        }
    }
}
