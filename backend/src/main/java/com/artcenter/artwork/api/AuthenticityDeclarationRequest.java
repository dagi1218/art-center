package com.artcenter.artwork.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AuthenticityDeclarationRequest(
        @NotBlank @Size(max = 2500) String declaration,
        @Size(max = 500) String evidenceUrl
) { }
