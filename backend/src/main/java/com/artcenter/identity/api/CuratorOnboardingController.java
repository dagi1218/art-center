package com.artcenter.identity.api;

import com.artcenter.identity.application.CuratorOnboardingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Endpoints for independent curator applications and admin invitations (ART-65, FR-GOV-001).
 */
@RestController
@RequestMapping("/api/v1/onboarding/curator")
@Tag(name = "Onboarding", description = "Artist and curator authorization onboarding workflows")
public class CuratorOnboardingController {

    private final CuratorOnboardingService curatorService;

    public CuratorOnboardingController(CuratorOnboardingService curatorService) {
        this.curatorService = curatorService;
    }

    @PostMapping("/apply")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Submit a curator authorization application (ART-65)")
    public CuratorApplicationResponse apply(@Valid @RequestBody CuratorApplicationRequest request) {
        return curatorService.submitApplication(request);
    }

    @GetMapping("/application")
    @Operation(summary = "View caller's latest curator application and status (ART-65)")
    public CuratorApplicationResponse getMyApplication() {
        return curatorService.getMyApplication();
    }

    @GetMapping("/applications")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List queued curator applications for admin review (ART-65 / ART-66)")
    public Page<CuratorApplicationResponse> listApplications(
            @RequestParam(defaultValue = "PENDING") String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return curatorService.listApplicationsForReview(status, page, size);
    }

    @PostMapping("/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Issue a curator onboarding invitation (ADMIN only, ART-65)")
    public CuratorInvitationResponse issueInvitation(@Valid @RequestBody CuratorInvitationRequest request) {
        return curatorService.issueInvitation(request);
    }

    @GetMapping("/invitations")
    @Operation(summary = "List curator invitations issued by admin or addressed to caller (ART-65)")
    public List<CuratorInvitationResponse> listInvitations() {
        return curatorService.listInvitations();
    }

    @PostMapping("/invitations/{token}/accept")
    @Operation(summary = "Accept a curator invitation token for the matching verified email (ART-65)")
    public CuratorInvitationResponse acceptInvitation(@PathVariable String token) {
        return curatorService.acceptInvitation(token);
    }
}
