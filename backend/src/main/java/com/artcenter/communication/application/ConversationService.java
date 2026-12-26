
package com.artcenter.communication.application;

import com.artcenter.communication.api.ConversationSummary;
import com.artcenter.communication.domain.Conversation;
import com.artcenter.communication.domain.ConversationParticipant;
import com.artcenter.communication.domain.Message;
import com.artcenter.communication.infrastructure.ConversationParticipantRepository;
import com.artcenter.communication.infrastructure.ConversationRepository;
import com.artcenter.communication.infrastructure.MessageRepository;
import com.artcenter.identity.application.UserLookupPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class ConversationService {

    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final UserLookupPort userLookupPort;
    private final UserBlockService userBlockService;
    private final MessageRepository messageRepository;

    public ConversationService(
            ConversationRepository conversationRepository,
            ConversationParticipantRepository participantRepository,
            UserLookupPort userLookupPort,
            UserBlockService userBlockService,
            MessageRepository messageRepository
    ) {
        this.conversationRepository = conversationRepository;
        this.participantRepository = participantRepository;
        this.userLookupPort = userLookupPort;
        this.userBlockService = userBlockService;
        this.messageRepository = messageRepository;
    }

    @Transactional
    public ConversationSummary startConversation(UUID senderId, UUID recipientId, UUID artworkId) {
        if (senderId == null || recipientId == null) {
            throw new IllegalArgumentException("User IDs are required.");
        }
        if (senderId.equals(recipientId)) {
            throw new IllegalArgumentException("You cannot start a conversation with yourself.");
        }
        if (!userLookupPort.existsById(senderId) || !userLookupPort.existsById(recipientId)) {
            throw new IllegalArgumentException("One or both user accounts do not exist.");
        }

        userBlockService.ensureCanInitiateDirectConversation(senderId, recipientId);

        String directKey = createDirectKey(senderId, recipientId, artworkId);
        Conversation conversation = conversationRepository
                .findDirectConversation(senderId, recipientId, artworkId)
                .orElse(null);

        if (conversation == null) {
            conversation = conversationRepository.saveAndFlush(new Conversation(artworkId, directKey));
            participantRepository.saveAll(List.of(
                    new ConversationParticipant(conversation, senderId),
                    new ConversationParticipant(conversation, recipientId)
            ));
        }

        return toSummary(conversation);
    }

    /**
     * Retrieves the latest conversation summary only when the requesting user
     * is one of the conversation participants.
     */
    @Transactional(readOnly = true)
    public ConversationSummary getConversationSummary(UUID conversationId, UUID userId) {
        if (conversationId == null || userId == null) {
            throw new IllegalArgumentException("Conversation ID and user ID are required.");
        }

        // Prevent users outside the conversation from accessing its summary.
        participantRepository.findByConversation_IdAndUserId(conversationId, userId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Conversation not found or access denied."));

        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new IllegalArgumentException("Conversation not found."));

        return toSummary(conversation);
    }

    @Transactional(readOnly = true)
    public List<ConversationSummary> getConversations(UUID userId) {
        return getConversationsByArchiveStatus(userId, false);
    }

    @Transactional(readOnly = true)
    public List<ConversationSummary> getArchivedConversations(UUID userId) {
        return getConversationsByArchiveStatus(userId, true);
    }

    private List<ConversationSummary> getConversationsByArchiveStatus(UUID userId, boolean archived) {
        if (userId == null) {
            throw new IllegalArgumentException("User ID is required.");
        }
        return participantRepository
                .findAllByUserIdAndArchived(userId, archived)
                .stream()
                .sorted(Comparator.comparing(
                        participant -> participant.getConversation().getUpdatedAt(),
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .map(participant -> toSummary(participant.getConversation()))
                .toList();
    }

    @Transactional
    public void archiveConversation(UUID userId, UUID conversationId) {
        updateArchiveStatus(userId, conversationId, true);
    }

    @Transactional
    public void unarchiveConversation(UUID userId, UUID conversationId) {
        updateArchiveStatus(userId, conversationId, false);
    }

    private void updateArchiveStatus(UUID userId, UUID conversationId, boolean archived) {
        if (userId == null || conversationId == null) {
            throw new IllegalArgumentException("User ID and conversation ID are required.");
        }

        ConversationParticipant participant = participantRepository
                .findByConversation_IdAndUserId(conversationId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Conversation not found or access denied."));

        participant.setArchived(archived);
        participantRepository.save(participant);
    }

    private ConversationSummary toSummary(Conversation conversation) {
        List<UUID> participantIds = participantRepository
                .findAllByConversation_Id(conversation.getId())
                .stream()
                .map(ConversationParticipant::getUserId)
                .toList();

        Message latestMessage = messageRepository
                .findFirstByConversation_IdOrderByCreatedAtDescIdDesc(conversation.getId())
                .orElse(null);

        String lastMessagePreview = latestMessage == null
                ? null
                : latestMessage.getContent();

        return new ConversationSummary(
                conversation.getId(),
                participantIds,
                conversation.getArtworkId(),
                lastMessagePreview,
                latestMessage == null ? null : latestMessage.getCreatedAt()
        );
    }

    private String createDirectKey(UUID firstUserId, UUID secondUserId, UUID artworkId) {
        String participants = List.of(firstUserId, secondUserId)
                .stream()
                .sorted()
                .map(UUID::toString)
                .reduce((first, second) -> first + ":" + second)
                .orElseThrow();

        return participants + ":" + (artworkId == null ? "none" : artworkId.toString());
    }
}
