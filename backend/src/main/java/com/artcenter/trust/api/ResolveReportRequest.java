package com.artcenter.trust.api;

import com.artcenter.trust.domain.ModerationAction;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ResolveReportRequest(
        @NotNull
        ModerationAction action,

        @NotBlank
        @Size(max = 1000)
        String reason
) {
}