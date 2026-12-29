package com.artcenter.exhibition.api;

import jakarta.validation.constraints.NotBlank;

public record ExhibitionVisibilityRequest(@NotBlank String visibility) { }
