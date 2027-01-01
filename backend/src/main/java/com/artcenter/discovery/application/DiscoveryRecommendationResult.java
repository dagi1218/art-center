package com.artcenter.discovery.application;

import java.util.List;

public record DiscoveryRecommendationResult(
        List<ScoredArtworkResult> results,
        boolean degraded
) {
}
