package com.artcenter.exhibition.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record ExhibitionDecisionRequest(@NotBlank String decision, @Positive Integer wallSlot, String note) { }
