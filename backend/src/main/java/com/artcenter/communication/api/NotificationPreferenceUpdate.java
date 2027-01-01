package com.artcenter.communication.api;

import com.artcenter.communication.domain.NotificationCategory;
import jakarta.validation.constraints.NotNull;

public record NotificationPreferenceUpdate(
        @NotNull NotificationCategory category,
        @NotNull Boolean inAppEnabled,
        @NotNull Boolean emailEnabled,
        @NotNull Boolean smsEnabled,
        @NotNull Boolean pushEnabled
) {
    public NotificationPreferenceUpdate {
        if (smsEnabled == null) {
            smsEnabled = true;
        }
        if (pushEnabled == null) {
            pushEnabled = true;
        }
    }

    public NotificationPreferenceUpdate(
            NotificationCategory category,
            Boolean inAppEnabled,
            Boolean emailEnabled
    ) {
        this(category, inAppEnabled, emailEnabled, true, true);
    }
}
