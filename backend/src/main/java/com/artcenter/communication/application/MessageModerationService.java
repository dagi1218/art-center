package com.artcenter.communication.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.MessageModerationPort;
import com.artcenter.communication.domain.Message;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.communication.infrastructure.MessageRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class MessageModerationService implements MessageModerationPort {

    private final MessageRepository messageRepository;
    private final ApplicationEventPublisher eventPublisher;

    public MessageModerationService(
            MessageRepository messageRepository,
            ApplicationEventPublisher eventPublisher
    ) {
        this.messageRepository = messageRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public void hideMessage(UUID messageId, UUID reportId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "MESSAGE_NOT_FOUND",
                        "The reported message could not be found."
                ));

        message.hideForModeration();
        messageRepository.save(message);

        eventPublisher.publishEvent(new PlatformNotificationEvent(
                NotificationCategory.MODERATION,
                message.getSenderId(),
                "Message hidden after moderation review",
                "A message you sent was hidden following a review of a community-guidelines report.",
                "MODERATION_ACTION",
                reportId.toString(),
                Instant.now()
        ));
    }
}