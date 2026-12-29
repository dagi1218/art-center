package com.artcenter.trust.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SubmitModerationAppealRequest(
        @NotBlank @Size(max = 2000) String explanation
) {
}
