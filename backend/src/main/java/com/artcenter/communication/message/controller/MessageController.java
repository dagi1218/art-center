package com.artcenter.communication.message.controller;
import com.artcenter.communication.message.exception.ConversationAccessDeniedException;
import com.artcenter.communication.message.dto.MessageResponse;
import com.artcenter.communication.message.dto.SendMessageRequest;
import com.artcenter.communication.message.service.MessageService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/conversations/{conversationId}/messages")
public class MessageController {

    private final MessageService messageService;

    public MessageController(MessageService messageService) {
        this.messageService = messageService;
    }

    @PostMapping
    public ResponseEntity<MessageResponse> sendMessage(
            @PathVariable UUID conversationId,
            @Valid @RequestBody SendMessageRequest request
    ) {
        UUID senderId = getAuthenticatedUserId();

        MessageResponse response = messageService.sendMessage(
                conversationId,
                senderId,
                request.content()
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<MessageResponse>> getMessages(
            @PathVariable UUID conversationId
    ) {
        UUID requesterId = getAuthenticatedUserId();

        return ResponseEntity.ok(
                messageService.getMessages(conversationId, requesterId)
        );
    }

    private UUID getAuthenticatedUserId() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || authentication.getPrincipal() == null) {
            throw new ConversationAccessDeniedException(
                    "Authentication is required."
            );
        }

        try {
            return UUID.fromString(authentication.getPrincipal().toString());
        } catch (IllegalArgumentException ex) {
            throw new ConversationAccessDeniedException(
                    "Invalid authenticated user."
            );
        }
    }
}
