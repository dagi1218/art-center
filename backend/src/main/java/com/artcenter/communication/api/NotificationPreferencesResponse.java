package com.artcenter.communication.api;

import java.util.List;

public record NotificationPreferencesResponse(List<NotificationPreferenceItemResponse> categories) {
}
