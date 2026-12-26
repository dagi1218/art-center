package com.artcenter.communication.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record NotificationPreferencesRequest(
        @NotEmpty List<@Valid NotificationPreferenceUpdate> categories
) {
}
