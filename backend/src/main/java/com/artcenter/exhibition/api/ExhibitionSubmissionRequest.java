package com.artcenter.exhibition.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record ExhibitionSubmissionRequest(@NotNull UUID artworkId, @Size(max = 500) String curatorNote) { }
