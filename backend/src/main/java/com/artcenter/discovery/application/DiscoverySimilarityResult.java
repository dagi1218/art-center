package com.artcenter.discovery.application;

import java.util.List;

public record DiscoverySimilarityResult(
        String advisoryNotice,
        List<ScoredArtworkResult> results,
        boolean degraded
) {
}
