package com.artcenter.admin.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Decision payload matching ART-119 OpenAPI {@code AdminDecisionRequest} (ART-28).
 */
public record AdminDecisionRequest(
        @NotBlank(message = "Decision is required (APPROVE or REJECT).")
        String decision,

        @Size(max = 1000, message = "Decision reason must not exceed 1000 characters.")
        String reason
) {
}
