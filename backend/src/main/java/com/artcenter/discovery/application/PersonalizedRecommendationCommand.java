package com.artcenter.discovery.application;

import java.util.List;

/**
 * Command payload for personalized recommendations via FastAPI /v1/recommendations/personalized.
 */
public record PersonalizedRecommendationCommand(
        List<Candidate> candidates,
        List<String> editorialArtworkIds,
        Preferences preferences,
        List<BehaviorSignal> behaviorSignals,
        String searchSort,
        int limit
) {
    public record Candidate(
            String artworkId,
            boolean isPublic,
            String category,
            String medium,
            List<String> tags,
            Integer editorialRank
    ) {
    }

    public record Preferences(
            List<String> categories,
            List<String> mediums,
            List<String> tags
    ) {
    }

    public record BehaviorSignal(
            String artworkId,
            String action,
            String category,
            String medium,
            List<String> tags
    ) {
    }
}
