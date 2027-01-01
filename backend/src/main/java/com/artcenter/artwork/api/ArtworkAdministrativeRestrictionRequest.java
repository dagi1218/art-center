package com.artcenter.artwork.api;

import jakarta.validation.constraints.Size;

public record ArtworkAdministrativeRestrictionRequest(
        boolean restricted,
        @Size(max = 1000) String reason
) { }
