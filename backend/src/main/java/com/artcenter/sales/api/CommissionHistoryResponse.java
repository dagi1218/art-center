package com.artcenter.sales.api;

import com.artcenter.sales.domain.CommissionHistory;
import java.time.Instant;
import java.util.UUID;

public record CommissionHistoryResponse(
        UUID id,
        UUID actorId,
        String eventType,
        String previousStatus,
        String newStatus,
        String note,
        Instant createdAt
) {
    public static CommissionHistoryResponse from(CommissionHistory history) {
        return new CommissionHistoryResponse(
                history.getId(),
                history.getActorId(),
                history.getEventType(),
                history.getPreviousStatus(),
                history.getNewStatus(),
                history.getNote(),
                history.getCreatedAt()
        );
    }
}