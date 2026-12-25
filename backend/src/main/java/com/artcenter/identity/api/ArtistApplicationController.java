package com.artcenter.identity.api;

import com.artcenter.identity.api.ArtistApplicationHistoryResponse;
import com.artcenter.identity.application.ArtistApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Endpoints for artist authorization applications, resubmission, and history (ART-25, ART-29, ART-30).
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

    @PostMapping("/application/resubmit")
    @Operation(summary = "Resubmit a rejected artist application while preserving history and drafts (ART-29)")
    public ArtistApplicationResponse resubmitApplication(@Valid @RequestBody ArtistApplicationRequest request) {
        return applicationService.resubmitApplication(request);
    }

    @GetMapping("/application/history")
    @Operation(summary = "View immutable lifecycle and decision history for caller's application (ART-29, ART-30)")
    public List<ArtistApplicationHistoryResponse> getMyApplicationHistory() {
        return applicationService.getMyApplicationHistory();
    }

    @GetMapping("/{applicationId}/history")
    @Operation(summary = "View history for a specific artist application (applicant or admin only, ART-30)")
    public List<ArtistApplicationHistoryResponse> getApplicationHistory(@PathVariable UUID applicationId) {
        return applicationService.getApplicationHistory(applicationId);
    }
}
