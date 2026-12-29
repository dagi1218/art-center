package com.artcenter.communication.infrastructure;

import com.artcenter.communication.application.MessageLookupPort;
import com.artcenter.communication.domain.Message;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class MessageLookupAdapter implements MessageLookupPort {

    private final MessageRepository messageRepository;

    public MessageLookupAdapter(MessageRepository messageRepository) {
        this.messageRepository = messageRepository;
    }

    @Override
    public Optional<Message> findById(UUID messageId) {
        return messageRepository.findById(messageId);
    }
}
