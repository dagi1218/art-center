package com.artcenter.artwork.api;

import com.artcenter.artwork.domain.Visibility;
import jakarta.validation.constraints.NotNull;

public record PublishArtworkRequest(@NotNull Visibility visibility) { }
