package com.artcenter.trust.api;

import com.artcenter.trust.domain.Report;
import com.artcenter.trust.domain.ReportCategory;
import com.artcenter.trust.domain.ReportStatus;
import com.artcenter.trust.domain.ReportTargetType;

import java.time.Instant;
import java.util.UUID;

public record ReportResponse(
        UUID id,
        ReportTargetType targetType,
        UUID targetId,
        ReportCategory category,
        ReportStatus status,
        Instant createdAt
) {
    public static ReportResponse from(Report report) {
        return new ReportResponse(
                report.getId(),
                report.getTargetType(),
                report.getTargetId(),
                report.getCategory(),
                report.getStatus(),
                report.getCreatedAt()
        );
    }
}