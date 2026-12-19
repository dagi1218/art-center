package com.artcenter.communication.api;

import com.artcenter.communication.application.MessageService;
import com.artcenter.communication.domain.ConversationAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/conversations/{conversationId}/messages")
@Tag(name = "Communication", description = "Direct conversations, messaging, and account blocking")
public class MessageController {

    private final MessageService messageService;

    public MessageController(MessageService messageService) {
        this.messageService = messageService;
    }

    @PostMapping
    @Operation(summary = "Send message inside conversation (ART-88)")
    public ResponseEntity<MessageResponse> sendMessage(
            @PathVariable UUID conversationId,
            @Valid @RequestBody SendMessageRequest request
    ) {
        UUID senderId = getAuthenticatedUserId();
        MessageResponse response = messageService.sendMessage(conversationId, senderId, request.content());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    @Operation(summary = "Fetch conversation message thread (ART-88)")
    public ResponseEntity<List<MessageResponse>> getMessages(@PathVariable UUID conversationId) {
        UUID requesterId = getAuthenticatedUserId();
        return ResponseEntity.ok(messageService.getMessages(conversationId, requesterId));
    }

    private UUID getAuthenticatedUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getPrincipal() == null) {
            throw new ConversationAccessDeniedException("Authentication is required.");
        }
        try {
            return UUID.fromString(authentication.getPrincipal().toString());
        } catch (IllegalArgumentException ex) {
            throw new ConversationAccessDeniedException("Invalid authenticated user.");
        }
    }
}
