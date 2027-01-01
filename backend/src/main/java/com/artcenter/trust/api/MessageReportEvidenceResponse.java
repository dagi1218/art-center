package com.artcenter.trust.api;

import com.artcenter.communication.domain.Message;

import java.time.Instant;
import java.util.UUID;

public record MessageReportEvidenceResponse(
        UUID messageId,
        UUID senderId,
        String content,
        Instant createdAt
) {
    public static MessageReportEvidenceResponse from(Message message) {
        return new MessageReportEvidenceResponse(
                message.getId(),
                message.getSenderId(),
                message.getContent(),
                message.getCreatedAt()
        );
    }
}