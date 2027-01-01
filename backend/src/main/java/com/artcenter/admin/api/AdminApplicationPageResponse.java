package com.artcenter.admin.api;

import com.artcenter.identity.api.ArtistApplicationResponse;
import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Standard paginated envelope for admin onboarding review queue (ART-28).
 */
public record AdminApplicationPageResponse(
        List<ArtistApplicationResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static AdminApplicationPageResponse from(Page<ArtistApplicationResponse> page) {
        return new AdminApplicationPageResponse(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
