package com.artcenter.artwork.api;

import com.artcenter.artwork.domain.ArtworkSubmissionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateArtworkSubmissionRequest(
        @NotNull ArtworkSubmissionType type,
        @NotBlank @Size(max = 160) String targetReference,
        @NotBlank @Size(max = 2500) String details
) { }
