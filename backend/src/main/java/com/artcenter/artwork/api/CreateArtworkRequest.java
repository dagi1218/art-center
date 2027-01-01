package com.artcenter.artwork.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Request body for creating a draft artwork (ART-3, FR-AWK-001), aligned with docs/api/openapi.yaml.
 */
public record CreateArtworkRequest(
        @NotBlank @Size(max = 160) String title,
        @NotBlank @Size(max = 80) String medium,
        @NotBlank @Size(max = 80) String dimensions,
        @NotNull @Min(1900) @Max(2100) Integer year,
        @NotNull @DecimalMin("1") @Digits(integer = 12, fraction = 2) BigDecimal priceEtb,
        @Size(max = 80) String category,
        @Size(max = 2500) String description,
        @Size(max = 500)
        @Pattern(regexp = "^(https?://|/).+", message = "must start with http://, https://, or /")
        String imageUrl,
        Boolean authenticityConfirmed,
        // ART-3 additions (optional)
        @PastOrPresent LocalDate creationDate,
        @Size(max = 10) List<@NotBlank @Size(max = 40) String> tags
) {
}