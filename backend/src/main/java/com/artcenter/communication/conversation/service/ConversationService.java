
package com.artcenter.communication.conversation.service;

import com.artcenter.communication.blocking.service.UserBlockService;
import com.artcenter.communication.conversation.dto.ConversationSummary;
import com.artcenter.communication.conversation.entity.Conversation;
import com.artcenter.communication.conversation.entity.ConversationParticipant;
import com.artcenter.communication.conversation.repository.ConversationParticipantRepository;
import com.artcenter.communication.conversation.repository.ConversationRepository;
import com.artcenter.communication.conversation.repository.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class ConversationService {

    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final UserAccountRepository userAccountRepository;
    private final UserBlockService userBlockService;

    public ConversationService(
            ConversationRepository conversationRepository,
            ConversationParticipantRepository participantRepository,
            UserAccountRepository userAccountRepository,
            UserBlockService userBlockService
    ) {
        this.conversationRepository = conversationRepository;
        this.participantRepository = participantRepository;
        this.userAccountRepository = userAccountRepository;
        this.userBlockService = userBlockService;
    }

    @Transactional
    public ConversationSummary startConversation(
            UUID senderId,
            UUID recipientId,
            UUID artworkId
    ) {

        if (senderId == null || recipientId == null) {
            throw new IllegalArgumentException("User IDs are required.");
        }

        if (senderId.equals(recipientId)) {
            throw new IllegalArgumentException(
                    "You cannot start a conversation with yourself."
            );
        }

        if (!userAccountRepository.existsById(senderId)
                || !userAccountRepository.existsById(recipientId)) {
            throw new IllegalArgumentException(
                    "One or both user accounts do not exist."
            );
        }

        userBlockService.ensureCanInitiateDirectConversation(
                senderId, recipientId
        );

        String directKey = createDirectKey(
                senderId, recipientId, artworkId
        );

        Conversation conversation =
                conversationRepository.findDirectConversation(
                        senderId, recipientId, artworkId
                ).orElse(null);

        if (conversation == null) {
            conversation = conversationRepository.saveAndFlush(
                    new Conversation(artworkId, directKey)
            );

            participantRepository.saveAll(List.of(
                    new ConversationParticipant(conversation, senderId),
                    new ConversationParticipant(conversation, recipientId)
            ));
        }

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

    private List<ConversationSummary> getConversationsByArchiveStatus(
            UUID userId,
            boolean archived
    ) {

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

    private void updateArchiveStatus(
            UUID userId,
            UUID conversationId,
            boolean archived
    ) {

        if (userId == null || conversationId == null) {
            throw new IllegalArgumentException(
                    "User ID and conversation ID are required."
            );
        }

        ConversationParticipant participant =
                participantRepository
                        .findByConversation_IdAndUserId(conversationId, userId)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Conversation not found or access denied."
                        ));

        participant.setArchived(archived);
        participantRepository.save(participant);
    }

    private ConversationSummary toSummary(Conversation conversation) {

        List<UUID> participantIds =
                participantRepository
                        .findAllByConversation_Id(conversation.getId())
                        .stream()
                        .map(ConversationParticipant::getUserId)
                        .toList();

        return new ConversationSummary(
                conversation.getId(),
                participantIds,
                conversation.getArtworkId(),
                null,
                null
        );
    }

    private String createDirectKey(
            UUID firstUserId,
            UUID secondUserId,
            UUID artworkId
    ) {

        String participants = List.of(firstUserId, secondUserId)
                .stream()
                .sorted()
                .map(UUID::toString)
                .reduce((first, second) -> first + ":" + second)
                .orElseThrow();

        return participants + ":" +
                (artworkId == null ? "none" : artworkId.toString());
    }
}
