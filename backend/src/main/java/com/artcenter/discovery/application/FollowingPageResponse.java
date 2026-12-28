package com.artcenter.discovery.application;

import org.springframework.data.domain.Page;

import java.util.List;

public record FollowingPageResponse(
        List<FollowingItem> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static FollowingPageResponse from(Page<FollowingItem> result) {
        return new FollowingPageResponse(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }
}
