package com.artcenter.discovery.application;

import org.springframework.data.domain.Page;

import java.util.List;

public record ActivityFeedPageResponse(
        List<ActivityFeedItem> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static ActivityFeedPageResponse from(Page<ActivityFeedItem> result) {
        return new ActivityFeedPageResponse(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }
}
