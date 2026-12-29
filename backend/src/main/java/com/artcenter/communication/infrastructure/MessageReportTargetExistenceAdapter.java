package com.artcenter.communication.infrastructure;

import com.artcenter.common.ports.ReportTargetExistencePort;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class MessageReportTargetExistenceAdapter implements ReportTargetExistencePort {
    private final MessageRepository messageRepository;

    public MessageReportTargetExistenceAdapter(MessageRepository messageRepository) {
        this.messageRepository = messageRepository;
    }

    @Override
    public String supportedTargetType() {
        return "MESSAGE";
    }

    @Override
    public boolean exists(UUID targetId) {
        return messageRepository.existsById(targetId);
    }
}
