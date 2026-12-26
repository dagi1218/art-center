package com.artcenter.communication.api;

import com.artcenter.communication.domain.NotificationCategory;
import jakarta.validation.constraints.NotNull;

public record NotificationPreferenceUpdate(
        @NotNull NotificationCategory category,
        @NotNull Boolean inAppEnabled,
        @NotNull Boolean emailEnabled
) {
}
