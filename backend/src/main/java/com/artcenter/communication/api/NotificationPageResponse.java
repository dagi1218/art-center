package com.artcenter.communication.api;

import java.util.List;

/**
 * Paginated persistent notification inbox response (ART-95).
 */
public record NotificationPageResponse(
        List<NotificationItemResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        long unreadCount
) {
}
