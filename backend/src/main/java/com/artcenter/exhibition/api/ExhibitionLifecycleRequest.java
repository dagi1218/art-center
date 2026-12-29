package com.artcenter.exhibition.api;

import jakarta.validation.constraints.NotBlank;

public record ExhibitionLifecycleRequest(@NotBlank String status, String reason) { }
