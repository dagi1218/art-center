package com.artcenter.trust.api;

import com.artcenter.trust.domain.Report;
import com.artcenter.trust.domain.ReportCategory;
import com.artcenter.trust.domain.ReportStatus;
import com.artcenter.trust.domain.ReportTargetType;

import java.time.Instant;
import java.util.UUID;

public record ModeratorReportResponse(
        UUID id,
        UUID reporterId,
        ReportTargetType targetType,
        UUID targetId,
        ReportCategory category,
        String explanation,
        ReportStatus status,
        Instant createdAt,
        Instant updatedAt,
        UUID decisionModeratorId,
        com.artcenter.trust.domain.ModerationAction decisionAction,
        String decisionReason,
        Instant decidedAt
) {
    public static ModeratorReportResponse from(Report report) {
        return new ModeratorReportResponse(
                report.getId(),
                report.getReporterId(),
                report.getTargetType(),
                report.getTargetId(),
                report.getCategory(),
                report.getExplanation(),
                report.getStatus(),
                report.getCreatedAt(),
                report.getUpdatedAt(),
                report.getDecisionModeratorId(),
                report.getDecisionAction(),
                report.getDecisionReason(),
                report.getDecidedAt()
                        );
    }
}