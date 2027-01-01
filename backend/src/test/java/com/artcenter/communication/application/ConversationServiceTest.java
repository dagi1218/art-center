package com.artcenter.communication.application;

import com.artcenter.communication.api.ConversationSummary;
import com.artcenter.communication.domain.Conversation;
import com.artcenter.communication.domain.ConversationParticipant;
import com.artcenter.communication.domain.Message;
import com.artcenter.communication.domain.UserBlockedException;
import com.artcenter.communication.infrastructure.ConversationParticipantRepository;
import com.artcenter.communication.infrastructure.ConversationRepository;
import com.artcenter.communication.infrastructure.MessageRepository;
import com.artcenter.identity.application.UserLookupPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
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
    private UserLookupPort userLookupPort;

    @Mock
    private UserBlockService userBlockService;

    @Mock
    private MessageRepository messageRepository;

    @InjectMocks
    private ConversationService conversationService;

    @Test
    void shouldRejectConversationWithSelf() {
        UUID userId = UUID.randomUUID();

        assertThrows(IllegalArgumentException.class,
                () -> conversationService.startConversation(userId, userId, null));

        verifyNoInteractions(userLookupPort);
        verifyNoInteractions(conversationRepository);
    }

    @Test
    void shouldRejectWhenRecipientDoesNotExist() {
        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();

        when(userLookupPort.existsById(senderId)).thenReturn(true);
        when(userLookupPort.existsById(recipientId)).thenReturn(false);

        assertThrows(IllegalArgumentException.class,
                () -> conversationService.startConversation(senderId, recipientId, null));

        verifyNoInteractions(userBlockService);
        verifyNoInteractions(conversationRepository);
    }

    @Test
    void shouldRejectWhenRecipientHasBlockedSender() {
        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();

        when(userLookupPort.existsById(senderId)).thenReturn(true);
        when(userLookupPort.existsById(recipientId)).thenReturn(true);
        doThrow(new UserBlockedException())
                .when(userBlockService)
                .ensureCanInitiateDirectConversation(senderId, recipientId);

        assertThrows(UserBlockedException.class,
                () -> conversationService.startConversation(senderId, recipientId, null));

        verifyNoInteractions(conversationRepository);
    }

    @Test
    void shouldReturnExistingConversation() {
        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        Conversation existing = new Conversation(null, "existing-key");

        when(userLookupPort.existsById(senderId)).thenReturn(true);
        when(userLookupPort.existsById(recipientId)).thenReturn(true);
        when(conversationRepository.findDirectConversation(senderId, recipientId, null))
                .thenReturn(Optional.of(existing));
        when(participantRepository.findAllByConversation_Id(null)).thenReturn(List.of());

        ConversationSummary result = conversationService.startConversation(senderId, recipientId, null);

        assertNotNull(result);
        verify(conversationRepository, never()).saveAndFlush(any());
        verify(participantRepository, never()).saveAll(anyList());
    }

    @Test
    void shouldArchiveOnlyRequestingParticipantsRecord() {
        UUID userId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        Conversation conversation = new Conversation(null, "test-key");
        ConversationParticipant participant = new ConversationParticipant(conversation, userId);

        when(participantRepository.findByConversation_IdAndUserId(conversationId, userId))
                .thenReturn(Optional.of(participant));

        conversationService.archiveConversation(userId, conversationId);

        assertTrue(participant.isArchived());
        verify(participantRepository).save(participant);
    }

    @Test
    void shouldUnarchiveOnlyRequestingParticipantsRecord() {
        UUID userId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        Conversation conversation = new Conversation(null, "test-key");
        ConversationParticipant participant = new ConversationParticipant(conversation, userId);
        participant.setArchived(true);

        when(participantRepository.findByConversation_IdAndUserId(conversationId, userId))
                .thenReturn(Optional.of(participant));

        conversationService.unarchiveConversation(userId, conversationId);

        assertFalse(participant.isArchived());
        verify(participantRepository).save(participant);
    }

    @Test
    void shouldRejectArchiveWhenUserIsNotParticipant() {
        UUID userId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();

        when(participantRepository.findByConversation_IdAndUserId(conversationId, userId))
                .thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class,
                () -> conversationService.archiveConversation(userId, conversationId));
        verify(participantRepository, never()).save(any());
    }

    @Test
    void shouldRetrieveActiveAndArchivedConversationsSeparately() {
        UUID userId = UUID.randomUUID();

        when(participantRepository.findAllByUserIdAndArchived(userId, false)).thenReturn(List.of());
        when(participantRepository.findAllByUserIdAndArchived(userId, true)).thenReturn(List.of());

        assertTrue(conversationService.getConversations(userId).isEmpty());
        assertTrue(conversationService.getArchivedConversations(userId).isEmpty());

        verify(participantRepository).findAllByUserIdAndArchived(userId, false);
        verify(participantRepository).findAllByUserIdAndArchived(userId, true);
    }

    @Test
    void archivedConversationKeepsSharedParticipantsAndLatestMessageHistory() {
        UUID userId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        Instant messageAt = Instant.parse("2026-12-30T10:15:00Z");
        Conversation conversation = new Conversation(null, "archive-history-key");
        ReflectionTestUtils.setField(conversation, "id", conversationId);
        ReflectionTestUtils.setField(conversation, "updatedAt", messageAt);
        ConversationParticipant archivedParticipant = new ConversationParticipant(conversation, userId);
        archivedParticipant.setArchived(true);
        ConversationParticipant otherParticipant = new ConversationParticipant(conversation, otherUserId);
        Message latestMessage = mock(Message.class);
        when(latestMessage.getContent()).thenReturn("The agreed delivery date is Friday.");
        when(latestMessage.getCreatedAt()).thenReturn(messageAt);

        when(participantRepository.findAllByUserIdAndArchived(userId, true)).thenReturn(List.of(archivedParticipant));
        when(participantRepository.findAllByConversation_Id(conversationId))
                .thenReturn(List.of(archivedParticipant, otherParticipant));
        when(messageRepository.findFirstByConversation_IdOrderByCreatedAtDescIdDesc(conversationId))
                .thenReturn(Optional.of(latestMessage));

        var archived = conversationService.getArchivedConversations(userId);

        assertEquals(1, archived.size());
        assertEquals(conversationId, archived.get(0).id());
        assertEquals(List.of(userId, otherUserId), archived.get(0).participantIds());
        assertEquals("The agreed delivery date is Friday.", archived.get(0).lastMessagePreview());
        assertEquals(messageAt, archived.get(0).lastMessageAt());
        verify(messageRepository).findFirstByConversation_IdOrderByCreatedAtDescIdDesc(conversationId);
    }
}
