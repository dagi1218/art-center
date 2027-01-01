package com.artcenter.identity.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Payload for staging or editing a private artwork draft inside the pending artist workspace (ART-27).
 */
public record PrivateDraftRequest(
        @NotBlank(message = "Artwork title is required.")
        @Size(min = 1, max = 160, message = "Title must be between 1 and 160 characters.")
        String title,

        @NotBlank(message = "Artwork medium is required.")
        @Size(min = 1, max = 80, message = "Medium must be between 1 and 80 characters.")
        String medium,

        @NotBlank(message = "Artwork dimensions are required.")
        @Size(min = 1, max = 80, message = "Dimensions must be between 1 and 80 characters.")
        String dimensions,

        @NotNull(message = "Creation year is required.")
        @Min(value = 1900, message = "Year must be 1900 or later.")
        @Max(value = 2100, message = "Year must be 2100 or earlier.")
        Integer year,

        @NotNull(message = "Estimated price in ETB is required.")
        @DecimalMin(value = "1", message = "Price must be at least 1 ETB.")
        BigDecimal priceEtb,

        @Size(max = 80, message = "Category must not exceed 80 characters.")
        String category,

        @Size(max = 2500, message = "Description must not exceed 2500 characters.")
        String description,

        @Size(max = 500, message = "Image URL must not exceed 500 characters.")
        String imageUrl,

        Boolean authenticityConfirmed,

        String lifecycleState,

        String visibility
) {
}
