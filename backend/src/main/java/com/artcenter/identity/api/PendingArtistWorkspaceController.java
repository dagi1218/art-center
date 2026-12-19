package com.artcenter.identity.api;

import com.artcenter.artwork.application.ArtworkDraftView;
import com.artcenter.identity.application.PendingArtistWorkspaceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Restricted workspace endpoints for PENDING artist applicants and authorized admin review (ART-27, FR-ART-002).
 */
@RestController
@RequestMapping("/api/v1/onboarding/artist")
@Tag(name = "Onboarding", description = "Artist authorization onboarding workflows")
public class PendingArtistWorkspaceController {

    private final PendingArtistWorkspaceService workspaceService;

    public PendingArtistWorkspaceController(PendingArtistWorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    @GetMapping("/workspace")
    @Operation(summary = "Access restricted pending-applicant workspace & private drafts (ART-27)")
    public PendingArtistWorkspaceResponse getMyWorkspace() {
        return workspaceService.getMyWorkspace();
    }

    @GetMapping("/workspace/{applicantId}")
    @Operation(summary = "Inspect a pending applicant's workspace (owner or ADMIN only, ART-27)")
    public PendingArtistWorkspaceResponse getWorkspaceForApplicant(@PathVariable UUID applicantId) {
        return workspaceService.getWorkspaceForApplicant(applicantId);
    }

    @PatchMapping("/application")
    @Operation(summary = "Update applicant profile details while application remains PENDING (ART-27)")
    public ArtistApplicationResponse updatePendingApplication(
            @Valid @RequestBody UpdatePendingApplicationRequest request
    ) {
        return workspaceService.updatePendingApplication(request);
    }

    @PostMapping("/workspace/drafts")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a private artwork draft inside pending workspace (ART-27)")
    public ArtworkDraftView createPrivateDraft(@Valid @RequestBody PrivateDraftRequest request) {
        return workspaceService.createPrivateDraft(request);
    }

    @PatchMapping("/workspace/drafts/{draftId}")
    @Operation(summary = "Update a private artwork draft inside pending workspace (ART-27)")
    public ArtworkDraftView updatePrivateDraft(
            @PathVariable UUID draftId,
            @Valid @RequestBody PrivateDraftRequest request
    ) {
        return workspaceService.updatePrivateDraft(draftId, request);
    }

    @DeleteMapping("/workspace/drafts/{draftId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a private artwork draft inside pending workspace (ART-27)")
    public void deletePrivateDraft(@PathVariable UUID draftId) {
        workspaceService.deletePrivateDraft(draftId);
    }
}
