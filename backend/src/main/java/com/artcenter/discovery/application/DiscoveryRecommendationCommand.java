package com.artcenter.discovery.application;

import java.util.List;

/**
 * Internal command for requesting ranked artwork recommendations (ART-106).
 */
public record DiscoveryRecommendationCommand(
        String userId,
        List<String> preferredCategories,
        List<DiscoveryCandidateInput> candidates,
        int limit
) {
}
