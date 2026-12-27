package com.artcenter.artwork.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SensitiveArtworkDecisionRequest(@NotBlank @Size(max = 1000) String note) { }
