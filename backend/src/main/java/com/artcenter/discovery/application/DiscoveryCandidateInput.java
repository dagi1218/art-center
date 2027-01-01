package com.artcenter.discovery.application;

/**
 * Candidate artwork summary passed from core backend repositories to the discovery engine (ART-106).
 */
public record DiscoveryCandidateInput(
        String artworkId,
        String category
) {
}
