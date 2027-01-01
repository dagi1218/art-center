package com.artcenter.discovery.application;

public record ScoredArtworkResult(
        String artworkId,
        double score
) {
}
