package com.artcenter.sales.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request for submitting a general or artwork-specific inquiry to an artist.
 */
public record ArtworkInquiryRequest(

        @NotNull(message = "Artist ID is required.")
        UUID artistId,

        // Optional: null means this is a general inquiry.
        UUID artworkId,

        @NotBlank(message = "Inquiry message cannot be empty.")
        @Size(min = 5, max = 2000,
                message = "Inquiry message must be between 5 and 2000 characters.")
        String message
) {
}