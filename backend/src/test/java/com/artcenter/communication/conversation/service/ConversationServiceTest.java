
package com.artcenter.communication.conversation.service;

import com.artcenter.communication.blocking.service.UserBlockService;
import com.artcenter.communication.conversation.dto.ConversationSummary;
import com.artcenter.communication.conversation.entity.Conversation;
import com.artcenter.communication.conversation.repository.ConversationParticipantRepository;
import com.artcenter.communication.conversation.repository.ConversationRepository;
import com.artcenter.communication.conversation.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConversationServiceTest {

    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private ConversationParticipantRepository participantRepository;

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private UserBlockService userBlockService;

    @InjectMocks
    private ConversationService conversationService;

    @Test
    void shouldRejectConversationWithSelf() {
        UUID userId = UUID.randomUUID();

        assertThrows(
                IllegalArgumentException.class,
                () -> conversationService.startConversation(
                        userId, userId, null
                )
        );

        verifyNoInteractions(userAccountRepository);
        verifyNoInteractions(conversationRepository);
    }

    @Test
    void shouldRejectWhenRecipientDoesNotExist() {
        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();

        when(userAccountRepository.existsById(senderId)).thenReturn(true);
        when(userAccountRepository.existsById(recipientId)).thenReturn(false);

        assertThrows(
                IllegalArgumentException.class,
                () -> conversationService.startConversation(
                        senderId, recipientId, null
                )
        );

        verifyNoInteractions(userBlockService);
        verifyNoInteractions(conversationRepository);
    }

    @Test
    void shouldRejectWhenRecipientHasBlockedSender() {
        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();

        when(userAccountRepository.existsById(senderId)).thenReturn(true);
        when(userAccountRepository.existsById(recipientId)).thenReturn(true);

        doThrow(new com.artcenter.communication.blocking.exception.UserBlockedException())
                .when(userBlockService)
                .ensureCanInitiateDirectConversation(senderId, recipientId);

        assertThrows(
                com.artcenter.communication.blocking.exception.UserBlockedException.class,
                () -> conversationService.startConversation(
                        senderId, recipientId, null
                )
        );

        verifyNoInteractions(conversationRepository);
    }

    @Test
    void shouldReturnExistingConversation() {
        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();

        Conversation existing = new Conversation(null, "existing-key");

        when(userAccountRepository.existsById(senderId)).thenReturn(true);
        when(userAccountRepository.existsById(recipientId)).thenReturn(true);
        when(conversationRepository.findDirectConversation(
                senderId, recipientId, null
        )).thenReturn(Optional.of(existing));
        when(participantRepository.findAllByConversation_Id(null))
                .thenReturn(java.util.List.of());

        ConversationSummary result =
                conversationService.startConversation(
                        senderId, recipientId, null
                );

        assertNotNull(result);
        verify(conversationRepository, never()).saveAndFlush(any());
        verify(participantRepository, never()).saveAll(anyList());
    }
}
