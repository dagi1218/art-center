package com.artcenter.discovery.api;

import com.artcenter.discovery.domain.RecommendationPreferences;

import java.util.List;

public record DiscoveryPreferencesResponse(
        List<String> preferredCategories,
        List<String> preferredMediums
) {
    public DiscoveryPreferencesResponse {
        preferredCategories = List.copyOf(preferredCategories);
        preferredMediums = List.copyOf(preferredMediums);
    }

    public static DiscoveryPreferencesResponse defaults() {
        return new DiscoveryPreferencesResponse(List.of(), List.of());
    }

    public static DiscoveryPreferencesResponse from(RecommendationPreferences preferences) {
        return new DiscoveryPreferencesResponse(
                preferences.getPreferredCategories(),
                preferences.getPreferredMediums()
        );
    }
}
