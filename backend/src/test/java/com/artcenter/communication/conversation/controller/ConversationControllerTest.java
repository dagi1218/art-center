
package com.artcenter.communication.conversation.controller;

import com.artcenter.communication.conversation.dto.ConversationSummary;
import com.artcenter.communication.conversation.dto.CreateConversationRequest;
import com.artcenter.communication.conversation.service.ConversationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConversationControllerTest {

    @Mock
    private ConversationService conversationService;

    @InjectMocks
    private ConversationController conversationController;

    private UUID senderId;
    private UUID recipientId;
    private UUID conversationId;

    @BeforeEach
    void setUp() {
        senderId = UUID.randomUUID();
        recipientId = UUID.randomUUID();
        conversationId = UUID.randomUUID();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        senderId.toString(),
                        null,
                        List.of()
                )
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void startConversationReturnsCreatedResponse() {
        ConversationSummary summary = new ConversationSummary(
                conversationId,
                List.of(senderId, recipientId),
                null,
                null,
                null
        );

        when(conversationService.startConversation(
                senderId, recipientId, null
        )).thenReturn(summary);

        ResponseEntity<ConversationSummary> response =
                conversationController.startConversation(
                        new CreateConversationRequest(recipientId, null)
                );

        assertEquals(201, response.getStatusCode().value());
        assertEquals(conversationId, response.getBody().id());

        verify(conversationService).startConversation(
                senderId, recipientId, null
        );
    }

    @Test
    void getConversationsReturnsAuthenticatedUsersConversations() {
        ConversationSummary summary = new ConversationSummary(
                conversationId,
                List.of(senderId, recipientId),
                null,
                null,
                null
        );

        when(conversationService.getConversations(senderId))
                .thenReturn(List.of(summary));

        ResponseEntity<List<ConversationSummary>> response =
                conversationController.getConversations();

        assertEquals(200, response.getStatusCode().value());
        assertEquals(1, response.getBody().size());
        assertEquals(conversationId, response.getBody().get(0).id());

        verify(conversationService).getConversations(senderId);
    }

    @Test
    void getConversationsRejectsUnauthenticatedUser() {
        SecurityContextHolder.clearContext();

        assertThrows(
                AccessDeniedException.class,
                () -> conversationController.getConversations()
        );

        verifyNoInteractions(conversationService);
    }

    @Test
    void startConversationUsesAuthenticatedUserAsSender() {
        when(conversationService.startConversation(
                senderId, recipientId, null
        )).thenReturn(new ConversationSummary(
                conversationId,
                List.of(senderId, recipientId),
                null,
                null,
                null
        ));

        conversationController.startConversation(
                new CreateConversationRequest(recipientId, null)
        );

        verify(conversationService).startConversation(
                senderId, recipientId, null
        );
    }

    @Test
    void getArchivedConversationsReturnsAuthenticatedUsersArchivedConversations() {
        ConversationSummary summary = new ConversationSummary(
                conversationId,
                List.of(senderId, recipientId),
                null,
                null,
                null
        );

        when(conversationService.getArchivedConversations(senderId))
                .thenReturn(List.of(summary));

        ResponseEntity<List<ConversationSummary>> response =
                conversationController.getArchivedConversations();

        assertEquals(200, response.getStatusCode().value());
        assertEquals(1, response.getBody().size());
        assertEquals(conversationId, response.getBody().get(0).id());

        verify(conversationService).getArchivedConversations(senderId);
    }

    @Test
    void archiveConversationUsesAuthenticatedUser() {
        ResponseEntity<Void> response =
                conversationController.archiveConversation(conversationId);

        assertEquals(204, response.getStatusCode().value());

        verify(conversationService).archiveConversation(
                senderId, conversationId
        );
    }

    @Test
    void unarchiveConversationUsesAuthenticatedUser() {
        ResponseEntity<Void> response =
                conversationController.unarchiveConversation(conversationId);

        assertEquals(204, response.getStatusCode().value());

        verify(conversationService).unarchiveConversation(
                senderId, conversationId
        );
    }
}
