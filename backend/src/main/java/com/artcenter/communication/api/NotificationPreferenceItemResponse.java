package com.artcenter.communication.api;

import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.communication.domain.NotificationPreference;

public record NotificationPreferenceItemResponse(
        NotificationCategory category,
        boolean inAppEnabled,
        boolean emailEnabled,
        boolean essential
) {
    public static NotificationPreferenceItemResponse from(NotificationPreference preference) {
        return new NotificationPreferenceItemResponse(
                preference.getCategory(),
                preference.isInAppEnabled(),
                preference.isEmailEnabled(),
                preference.getCategory().isEssential()
        );
    }

    public static NotificationPreferenceItemResponse defaults(NotificationCategory category) {
        return new NotificationPreferenceItemResponse(
                category,
                true,
                true,
                category.isEssential()
        );
    }
}
