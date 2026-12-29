package com.artcenter.trust.api;

import com.artcenter.trust.domain.ModerationAppeal;
import com.artcenter.trust.domain.ModerationAppealStatus;
import com.artcenter.trust.domain.ModerationEnforcement;

import java.time.Instant;
import java.util.UUID;

public record ModerationAppealResponse(
        UUID id,
        UUID enforcementId,
        String enforcementAction,
        String targetType,
        UUID targetId,
        String enforcementReason,
        UUID appellantId,
        String explanation,
        ModerationAppealStatus status,
        Instant submittedAt,
        UUID reviewerId,
        String reviewerReason,
        Instant reviewedAt
) {
        public static ModerationAppealResponse from(
            ModerationAppeal appeal,
            ModerationEnforcement enforcement
        ) {
        return new ModerationAppealResponse(
                appeal.getId(), appeal.getEnforcementId(), enforcement.getAction(),
                enforcement.getTargetType(), enforcement.getTargetId(), enforcement.getReason(), appeal.getAppellantId(),
                appeal.getExplanation(), appeal.getStatus(), appeal.getSubmittedAt(),
                appeal.getReviewerId(), appeal.getReviewerReason(), appeal.getReviewedAt()
        );
    }
}
