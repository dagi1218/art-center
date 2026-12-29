package com.artcenter.trust.api;

import com.artcenter.trust.domain.ModerationEnforcement;

import java.time.Instant;
import java.util.UUID;

public record AppealableEnforcementResponse(
        UUID enforcementId,
        String action,
        String targetType,
        UUID targetId,
        String reason,
        Instant createdAt
) {
    public static AppealableEnforcementResponse from(ModerationEnforcement enforcement) {
        return new AppealableEnforcementResponse(enforcement.getId(), enforcement.getAction(),
                enforcement.getTargetType(), enforcement.getTargetId(), enforcement.getReason(),
                enforcement.getCreatedAt());
    }
}
