package com.artcenter.artwork.api;

import com.artcenter.artwork.domain.SensitiveChangeType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SensitiveArtworkChangeRequest(
        @NotNull SensitiveChangeType changeType,
        @NotBlank @Size(max = 2500) String requestedValue,
        @NotBlank @Size(max = 1000) String evidenceReference
) { }
