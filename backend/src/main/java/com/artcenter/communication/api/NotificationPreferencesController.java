package com.artcenter.communication.api;

import com.artcenter.communication.application.NotificationPreferencesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications/preferences")
@Tag(name = "Communication")
public class NotificationPreferencesController {

    private final NotificationPreferencesService preferencesService;

    public NotificationPreferencesController(NotificationPreferencesService preferencesService) {
        this.preferencesService = preferencesService;
    }

    @GetMapping
    @Operation(summary = "View notification channel preferences")
    public NotificationPreferencesResponse getPreferences() {
        return preferencesService.getPreferences();
    }

    @PatchMapping
    @Operation(summary = "Update per-category in-app and email preferences")
    public NotificationPreferencesResponse updatePreferences(
            @Valid @RequestBody NotificationPreferencesRequest request
    ) {
        return preferencesService.updatePreferences(request);
    }
}
