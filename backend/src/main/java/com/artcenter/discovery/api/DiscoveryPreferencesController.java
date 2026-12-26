package com.artcenter.discovery.api;

import com.artcenter.discovery.application.RecommendationPreferencesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/discovery/preferences")
@Tag(name = "Discovery")
public class DiscoveryPreferencesController {

    private final RecommendationPreferencesService preferencesService;

    public DiscoveryPreferencesController(RecommendationPreferencesService preferencesService) {
        this.preferencesService = preferencesService;
    }

    @GetMapping
    @Operation(summary = "Get the authenticated user's recommendation preferences (ART-75)")
    public DiscoveryPreferencesResponse getPreferences() {
        return preferencesService.getCurrentPreferences();
    }

    @PatchMapping
    @Operation(summary = "Update the authenticated user's recommendation preferences (ART-75)")
    public DiscoveryPreferencesResponse updatePreferences(
            @Valid @RequestBody DiscoveryPreferencesPatchRequest request
    ) {
        return preferencesService.updateCurrentPreferences(request);
    }

    @DeleteMapping
    @Operation(summary = "Reset the authenticated user's recommendation preferences to defaults (ART-75)")
    public DiscoveryPreferencesResponse resetPreferences() {
        return preferencesService.resetCurrentPreferences();
    }
}
