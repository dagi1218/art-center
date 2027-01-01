package com.artcenter.trust.api;

import com.artcenter.trust.domain.ReportCategory;
import com.artcenter.trust.domain.ReportTargetType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record SubmitReportRequest(

        @NotNull(message = "Target type is required.")
        ReportTargetType targetType,

        @NotNull(message = "Target ID is required.")
        UUID targetId,

        @NotNull(message = "Report category is required.")
        ReportCategory category,

        @NotBlank(message = "Report explanation is required.")
        @Size(max = 2000, message = "Explanation cannot exceed 2000 characters.")
        String explanation

) {
}