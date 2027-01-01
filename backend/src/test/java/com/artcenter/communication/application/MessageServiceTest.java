package com.artcenter.communication.application;

import com.artcenter.communication.api.MessageResponse;
import com.artcenter.communication.domain.Conversation;
import com.artcenter.communication.domain.ConversationAccessDeniedException;
import com.artcenter.communication.domain.ConversationNotFoundException;
import com.artcenter.communication.domain.ConversationParticipant;
import com.artcenter.communication.domain.InvalidMessageException;
import com.artcenter.communication.domain.Message;
import com.artcenter.communication.infrastructure.ConversationParticipantRepository;
import com.artcenter.communication.infrastructure.ConversationRepository;
import com.artcenter.communication.infrastructure.MessageRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MessageServiceTest {

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private ConversationParticipantRepository participantRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private MessageService messageService;

    @Test
    void shouldSendMessageAndPublishNotificationEvent() {
        UUID conversationId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();

        Conversation conversation = mock(Conversation.class);
        when(conversation.getId()).thenReturn(conversationId);
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));

        ConversationParticipant sender = mock(ConversationParticipant.class);
        ConversationParticipant recipient = mock(ConversationParticipant.class);
        when(sender.getUserId()).thenReturn(senderId);
        when(recipient.getUserId()).thenReturn(recipientId);
        when(participantRepository.findAllByConversation_Id(conversationId)).thenReturn(List.of(sender, recipient));

        Instant createdAt = Instant.now();
        when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> {
            Message message = invocation.getArgument(0);
            ReflectionTestUtils.setField(message, "id", UUID.randomUUID());
            ReflectionTestUtils.setField(message, "createdAt", createdAt);
            return message;
        });

        MessageResponse response = messageService.sendMessage(conversationId, senderId, "Hello");

        assertNotNull(response.id());
        assertEquals(conversationId, response.conversationId());
        assertEquals(senderId, response.senderId());
        assertEquals("Hello", response.content());
        assertEquals(createdAt, response.createdAt());

        ArgumentCaptor<MessageCreatedEvent> eventCaptor = ArgumentCaptor.forClass(MessageCreatedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());

        MessageCreatedEvent event = eventCaptor.getValue();
        assertEquals(response.id(), event.messageId());
        assertEquals(conversationId, event.conversationId());
        assertEquals(senderId, event.senderId());
        assertEquals(List.of(recipientId), event.recipientIds());
        assertEquals(createdAt, event.createdAt());
    }

    @Test
    void shouldRejectSendingMessageWhenConversationDoesNotExist() {
        UUID conversationId = UUID.randomUUID();
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.empty());

        assertThrows(ConversationNotFoundException.class,
                () -> messageService.sendMessage(conversationId, UUID.randomUUID(), "Hello"));

        verifyNoInteractions(messageRepository);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void shouldRejectSendingMessageWhenUserIsNotParticipant() {
        UUID conversationId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        Conversation conversation = mock(Conversation.class);

        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(participantRepository.findAllByConversation_Id(conversationId)).thenReturn(List.of());

        assertThrows(ConversationAccessDeniedException.class,
                () -> messageService.sendMessage(conversationId, senderId, "Hello"));

        verifyNoInteractions(messageRepository);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void shouldRejectEmptyMessage() {
        UUID conversationId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        Conversation conversation = mock(Conversation.class);
        ConversationParticipant participant = mock(ConversationParticipant.class);

        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(participant.getUserId()).thenReturn(senderId);
        when(participantRepository.findAllByConversation_Id(conversationId)).thenReturn(List.of(participant));

        assertThrows(InvalidMessageException.class,
                () -> messageService.sendMessage(conversationId, senderId, "   "));

        verifyNoInteractions(messageRepository);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void shouldRetrieveMessagesForConversationParticipant() {
        UUID conversationId = UUID.randomUUID();
        UUID requesterId = UUID.randomUUID();

        when(conversationRepository.existsById(conversationId)).thenReturn(true);
        when(participantRepository.existsByConversation_IdAndUserId(conversationId, requesterId)).thenReturn(true);

        Message message = mock(Message.class);
        Conversation conversation = mock(Conversation.class);
        UUID messageId = UUID.randomUUID();
        Instant createdAt = Instant.now();

        when(message.getId()).thenReturn(messageId);
        when(message.getConversation()).thenReturn(conversation);
        when(conversation.getId()).thenReturn(conversationId);
        when(message.getSenderId()).thenReturn(requesterId);
        when(message.getContent()).thenReturn("Hello");
        when(message.getCreatedAt()).thenReturn(createdAt);
        when(messageRepository
            .findAllByConversation_IdAndModerationHiddenFalseOrderByCreatedAtAscIdAsc(conversationId))
            .thenReturn(List.of(message));

        List<MessageResponse> result = messageService.getMessages(conversationId, requesterId);

        assertEquals(1, result.size());
        assertEquals(messageId, result.get(0).id());
        assertEquals(conversationId, result.get(0).conversationId());
        assertEquals("Hello", result.get(0).content());
    }

    @Test
    void archivingDoesNotRemoveHistoryForEitherParticipant() {
        UUID conversationId = UUID.randomUUID();
        UUID requesterId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        Conversation conversation = mock(Conversation.class);
        when(conversation.getId()).thenReturn(conversationId);
        when(conversationRepository.existsById(conversationId)).thenReturn(true);
        when(participantRepository.existsByConversation_IdAndUserId(conversationId, requesterId)).thenReturn(true);
        when(participantRepository.existsByConversation_IdAndUserId(conversationId, otherUserId)).thenReturn(true);

        Message history = mock(Message.class);
        when(history.getId()).thenReturn(UUID.randomUUID());
        when(history.getConversation()).thenReturn(conversation);
        when(history.getSenderId()).thenReturn(otherUserId);
        when(history.getContent()).thenReturn("Delivery confirmed for Friday.");
        when(history.getCreatedAt()).thenReturn(Instant.parse("2026-12-30T10:15:00Z"));
        when(messageRepository
                .findAllByConversation_IdAndModerationHiddenFalseOrderByCreatedAtAscIdAsc(conversationId))
                .thenReturn(List.of(history));

        List<MessageResponse> archivedUserMessages = messageService.getMessages(conversationId, requesterId);
        List<MessageResponse> otherUserMessages = messageService.getMessages(conversationId, otherUserId);

        assertEquals(1, archivedUserMessages.size());
        assertEquals("Delivery confirmed for Friday.", archivedUserMessages.get(0).content());
        assertEquals(1, otherUserMessages.size());
        assertEquals("Delivery confirmed for Friday.", otherUserMessages.get(0).content());
        verify(participantRepository).existsByConversation_IdAndUserId(conversationId, requesterId);
        verify(participantRepository).existsByConversation_IdAndUserId(conversationId, otherUserId);
    }

    @Test
    void shouldRejectRetrievingMessagesWhenUserIsNotParticipant() {
        UUID conversationId = UUID.randomUUID();
        UUID requesterId = UUID.randomUUID();

        when(conversationRepository.existsById(conversationId)).thenReturn(true);
        when(participantRepository.existsByConversation_IdAndUserId(conversationId, requesterId)).thenReturn(false);

        assertThrows(ConversationAccessDeniedException.class,
                () -> messageService.getMessages(conversationId, requesterId));
        verifyNoInteractions(messageRepository);
    }

    @Test
    void shouldRejectRetrievingMessagesWhenConversationDoesNotExist() {
        UUID conversationId = UUID.randomUUID();
        when(conversationRepository.existsById(conversationId)).thenReturn(false);

        assertThrows(ConversationNotFoundException.class,
                () -> messageService.getMessages(conversationId, UUID.randomUUID()));
        verifyNoInteractions(messageRepository);
    }
}
