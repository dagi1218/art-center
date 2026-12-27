package com.artcenter.artwork.api;

import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record UpdateArtworkMetadataRequest(
        @NotBlank @Size(max = 160) String title,
        @Size(max = 2500) String description,
        @Size(max = 10) List<@NotBlank @Size(max = 40) String> tags,
        @NotBlank @Size(max = 80) String medium,
        @NotBlank @Size(max = 80) String dimensions,
        @PastOrPresent LocalDate creationDate
) { }
