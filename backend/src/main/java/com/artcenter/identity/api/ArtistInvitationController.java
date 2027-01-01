package com.artcenter.identity.api;

import com.artcenter.identity.application.ArtistInvitationService;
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

/**
 * Endpoints for issuing, inspecting, and accepting artist invitations (ART-26, FR-ART-001).
 */
@RestController
@RequestMapping("/api/v1/onboarding/artist/invitations")
@Tag(name = "Onboarding", description = "Artist authorization onboarding workflows")
public class ArtistInvitationController {

    private final ArtistInvitationService invitationService;

    public ArtistInvitationController(ArtistInvitationService invitationService) {
        this.invitationService = invitationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Issue an artist onboarding invitation (ADMIN or CURATOR only, ART-26)")
    public ArtistInvitationResponse issueInvitation(@Valid @RequestBody ArtistInvitationRequest request) {
        return invitationService.issueInvitation(request);
    }

    @GetMapping
    @Operation(summary = "List invitations issued by the caller (ADMIN/CURATOR) or addressed to the caller (ART-26)")
    public List<ArtistInvitationResponse> listInvitations() {
        return invitationService.listInvitations();
    }

    @GetMapping("/{token}")
    @Operation(summary = "Inspect an artist invitation token (ART-26)")
    public ArtistInvitationResponse getInvitation(@PathVariable String token) {
        return invitationService.getInvitation(token);
    }

    @PostMapping("/{token}/accept")
    @Operation(summary = "Accept an artist invitation token for the matching verified account (ART-26)")
    public ArtistInvitationResponse acceptInvitation(@PathVariable String token) {
        return invitationService.acceptInvitation(token);
    }
}
