package com.artcenter.discovery.application;

/**
 * Application port decoupling marketplace discovery features from the Python FastAPI transport (ART-106).
 */
public interface DiscoveryIntegrationPort {
    boolean isDiscoveryHealthy();

    DiscoveryRecommendationResult recommend(DiscoveryRecommendationCommand command);

    DiscoverySimilarityResult searchSimilar(
            byte[] imageBytes,
            String filename,
            String contentType,
            int limit
    );
}
