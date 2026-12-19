package com.artcenter.communication.api;

import com.artcenter.communication.application.ConversationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/conversations")
@Tag(name = "Communication", description = "Direct conversations, messaging, and account blocking")
public class ConversationController {

    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @PostMapping
    @Operation(summary = "Start or locate a direct conversation with another user (ART-87)")
    public ResponseEntity<ConversationSummary> startConversation(
            @Valid @RequestBody CreateConversationRequest request
    ) {
        UUID senderId = CommunicationPrincipalResolver.requireAuthenticatedUserId();
        ConversationSummary response = conversationService.startConversation(
                senderId,
                request.recipientUserId(),
                request.artworkId()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    @Operation(summary = "List non-archived direct conversations for authenticated user (ART-87, ART-89)")
    public ResponseEntity<List<ConversationSummary>> getConversations() {
        UUID userId = CommunicationPrincipalResolver.requireAuthenticatedUserId();
        return ResponseEntity.ok(conversationService.getConversations(userId));
    }

    @GetMapping("/archived")
    @Operation(summary = "List archived direct conversations for authenticated user (ART-89)")
    public ResponseEntity<List<ConversationSummary>> getArchivedConversations() {
        UUID userId = CommunicationPrincipalResolver.requireAuthenticatedUserId();
        return ResponseEntity.ok(conversationService.getArchivedConversations(userId));
    }

    @PatchMapping("/{conversationId}/archive")
    @Operation(summary = "Archive conversation in caller's personal inbox (ART-89)")
    public ResponseEntity<Void> archiveConversation(@PathVariable UUID conversationId) {
        UUID userId = CommunicationPrincipalResolver.requireAuthenticatedUserId();
        conversationService.archiveConversation(userId, conversationId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{conversationId}/unarchive")
    @Operation(summary = "Restore an archived conversation in caller's personal inbox (ART-89)")
    public ResponseEntity<Void> unarchiveConversation(@PathVariable UUID conversationId) {
        UUID userId = CommunicationPrincipalResolver.requireAuthenticatedUserId();
        conversationService.unarchiveConversation(userId, conversationId);
        return ResponseEntity.noContent().build();
    }
}
