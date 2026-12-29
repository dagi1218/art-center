package com.artcenter.discovery.application;

import java.util.List;

/**
 * Candidate visual features for stateless similar-by-image ranking via FastAPI.
 */
public record SimilarByImageCommand(
        byte[] imageBytes,
        String filename,
        String contentType,
        List<Candidate> candidates,
        int limit
) {
    public record Candidate(
            String artworkId,
            boolean isVisible,
            boolean isEligible,
            List<Double> visualFeatures
    ) {
    }
}
