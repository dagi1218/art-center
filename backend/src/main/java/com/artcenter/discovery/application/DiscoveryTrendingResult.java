package com.artcenter.discovery.application;

import java.util.List;

/**
 * Result wrapper for trending and popularity endpoints including degradation flag.
 */
public record DiscoveryTrendingResult(
        String status,
        List<ScoredArtworkResult> results,
        boolean degraded
) {
}
