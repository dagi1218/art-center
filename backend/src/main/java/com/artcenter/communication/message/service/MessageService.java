
package com.artcenter.communication.message.service;

import com.artcenter.communication.conversation.entity.Conversation;
import com.artcenter.communication.conversation.repository.ConversationParticipantRepository;
import com.artcenter.communication.conversation.repository.ConversationRepository;
import com.artcenter.communication.message.dto.MessageResponse;
import com.artcenter.communication.message.entity.Message;
import com.artcenter.communication.message.event.MessageCreatedEvent;
import com.artcenter.communication.message.exception.ConversationAccessDeniedException;
import com.artcenter.communication.message.exception.ConversationNotFoundException;
import com.artcenter.communication.message.exception.InvalidMessageException;
import com.artcenter.communication.message.repository.MessageRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class MessageService {

    private final MessageRepository messageRepository;
    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final ApplicationEventPublisher eventPublisher;

    public MessageService(
            MessageRepository messageRepository,
            ConversationRepository conversationRepository,
            ConversationParticipantRepository participantRepository,
            ApplicationEventPublisher eventPublisher
    ) {
        this.messageRepository = messageRepository;
        this.conversationRepository = conversationRepository;
        this.participantRepository = participantRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public MessageResponse sendMessage(
            UUID conversationId,
            UUID senderId,
            String content
    ) {
        Conversation conversation = conversationRepository
                .findById(conversationId)
                .orElseThrow(() ->
                        new ConversationNotFoundException(
                                "Conversation not found."
                        )
                );

        List<UUID> participantIds = participantRepository
                .findAllByConversation_Id(conversationId)
                .stream()
                .map(participant -> participant.getUserId())
                .toList();

        if (!participantIds.contains(senderId)) {
            throw new ConversationAccessDeniedException(
                    "You are not a participant in this conversation."
            );
        }

        if (content == null || content.isBlank()) {
            throw new InvalidMessageException(
                    "Message content cannot be empty."
            );
        }

        Message message = messageRepository.save(
                new Message(conversation, senderId, content.trim())
        );

        List<UUID> recipientIds = participantIds.stream()
                .filter(id -> !id.equals(senderId))
                .toList();

        eventPublisher.publishEvent(
                new MessageCreatedEvent(
                        message.getId(),
                        conversationId,
                        senderId,
                        recipientIds,
                        message.getCreatedAt()
                )
        );

        return toResponse(message);
    }

    @Transactional(readOnly = true)
    public List<MessageResponse> getMessages(
            UUID conversationId,
            UUID requesterId
    ) {
        if (!conversationRepository.existsById(conversationId)) {
            throw new ConversationNotFoundException(
                    "Conversation not found."
            );
        }

        boolean isParticipant = participantRepository
                .existsByConversation_IdAndUserId(
                        conversationId,
                        requesterId
                );

        if (!isParticipant) {
            throw new ConversationAccessDeniedException(
                    "You are not a participant in this conversation."
            );
        }

        return messageRepository
                .findAllByConversation_IdOrderByCreatedAtAscIdAsc(
                        conversationId
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private MessageResponse toResponse(Message message) {
        return new MessageResponse(
                message.getId(),
                message.getConversation().getId(),
                message.getSenderId(),
                message.getContent(),
                message.getCreatedAt()
        );
    }
}
