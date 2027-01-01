package com.artcenter.discovery.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record DiscoveryPreferencesPatchRequest(
        @Size(max = 20)
        List<@NotBlank @Size(max = 50) String> preferredCategories,

        @Size(max = 20)
        List<@NotBlank @Size(max = 50) String> preferredMediums
) {
}
