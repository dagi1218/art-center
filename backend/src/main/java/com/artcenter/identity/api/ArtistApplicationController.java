package com.artcenter.identity.api;

import com.artcenter.identity.application.ArtistApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints for artist authorization applications (ART-25, FR-ART-001).
 */
@RestController
@RequestMapping("/api/v1/onboarding/artist")
@Tag(name = "Onboarding", description = "Artist authorization onboarding workflows")
public class ArtistApplicationController {

    private final ArtistApplicationService applicationService;

    public ArtistApplicationController(ArtistApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @PostMapping("/apply")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Submit an artist authorization application (ART-25)")
    public ArtistApplicationResponse submitApplication(@Valid @RequestBody ArtistApplicationRequest request) {
        return applicationService.submitApplication(request);
    }

    @GetMapping("/application")
    @Operation(summary = "View current user's submitted artist application and status (ART-25)")
    public ArtistApplicationResponse getMyApplication() {
        return applicationService.getMyApplication();
    }
}
