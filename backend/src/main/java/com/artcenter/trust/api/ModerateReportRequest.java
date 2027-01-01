package com.artcenter.trust.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ModerateReportRequest(
        @NotBlank
        @Size(max = 1000)
        String reason
) {
}