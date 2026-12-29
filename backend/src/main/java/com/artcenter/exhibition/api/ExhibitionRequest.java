package com.artcenter.exhibition.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record ExhibitionRequest(
        @NotBlank @Size(min = 3, max = 160) String title,
        @NotBlank @Size(max = 5000) String description,
        @NotBlank @Size(max = 40) String format,
        @NotBlank String organizerType,
        UUID organizerId,
        UUID assignedCuratorId,
        @NotBlank String visibility,
        Instant startsAt,
        Instant endsAt,
        boolean openCall
) { }
