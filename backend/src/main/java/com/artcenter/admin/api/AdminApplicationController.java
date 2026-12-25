package com.artcenter.admin.api;

import com.artcenter.identity.api.ArtistApplicationResponse;
import com.artcenter.identity.application.ArtistApplicationReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Admin onboarding and verification review queue (ART-28, FR-ART-003).
 */
@RestController
@RequestMapping("/api/v1/admin/applications")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin", description = "Platform governance and onboarding review")
public class AdminApplicationController {

    private final ArtistApplicationReviewService reviewService;

    public AdminApplicationController(ArtistApplicationReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping
    @Operation(summary = "List onboarding applications for administrative review (ART-28)")
    public AdminApplicationPageResponse listApplications(
            @RequestParam(defaultValue = "ARTIST") String kind,
            @RequestParam(defaultValue = "PENDING") String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        // Curator (ART-66) and Institution (ART-68) queues plug into this endpoint in later sprints.
        if (!"ALL".equalsIgnoreCase(kind) && !"ARTIST".equalsIgnoreCase(kind)) {
            return new AdminApplicationPageResponse(java.util.List.of(), Math.max(page, 0), size, 0, 0);
        }
        return AdminApplicationPageResponse.from(reviewService.listApplications(status, page, size));
    }

    @PostMapping("/{applicationId}/decision")
    @Operation(summary = "Approve or reject a pending artist application (ART-28)")
    public ArtistApplicationResponse decide(
            @PathVariable UUID applicationId,
            @Valid @RequestBody AdminDecisionRequest request
    ) {
        return reviewService.decide(applicationId, request.decision(), request.reason());
    }
}
