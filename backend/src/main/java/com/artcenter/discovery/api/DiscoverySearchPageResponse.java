package com.artcenter.discovery.api;

import java.util.List;

public record DiscoverySearchPageResponse(
        List<DiscoverySearchItem> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}
