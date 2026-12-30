package com.artcenter.admin.api;

import com.artcenter.admin.domain.AuditLogEntry;

import java.time.Instant;
import java.util.UUID;

public record AuditLogResponse(
        UUID id,
        UUID actorId,
        String action,
        String targetType,
        String targetId,
        String previousState,
        String newState,
        String reason,
        Instant createdAt
) {
    public static AuditLogResponse from(AuditLogEntry entry) {
        return new AuditLogResponse(
                entry.getId(),
                entry.getActorId(),
                entry.getAction(),
                entry.getTargetType(),
                entry.getTargetId(),
                entry.getPreviousState(),
                entry.getNewState(),
                entry.getReason(),
                entry.getCreatedAt()
        );
    }
}
