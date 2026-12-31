package com.artcenter.identity.api;

import com.artcenter.identity.application.InstitutionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Endpoints for creating and managing institutional profiles (ART-67, FR-GOV-003).
 */
@RestController
@RequestMapping("/api/v1/institutions")
@Tag(name = "Onboarding", description = "Artist/Curator applications, invitations, pending workspace & institutions")
public class InstitutionController {

    private final InstitutionService institutionService;

    public InstitutionController(InstitutionService institutionService) {
        this.institutionService = institutionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a gallery or institutional profile in UNVERIFIED state (ART-67)")
    public InstitutionProfileResponse createInstitution(@Valid @RequestBody InstitutionRequest request) {
        return institutionService.createInstitution(request);
    }

    @GetMapping
    @Operation(summary = "List institutional profiles (optionally filtered by verificationStatus, ART-67)")
    public List<InstitutionProfileResponse> listInstitutions(
            @RequestParam(name = "status", required = false) String status
    ) {
        return institutionService.listInstitutions(status);
    }

    @GetMapping("/mine")
    @Operation(summary = "List institutions managed by the authenticated representative (ART-67)")
    public List<InstitutionProfileResponse> listMyInstitutions() {
        return institutionService.listMyInstitutions();
    }

    @GetMapping("/{institutionId}")
    @Operation(summary = "Retrieve institutional profile details (ART-67)")
    public InstitutionProfileResponse getInstitution(@PathVariable UUID institutionId) {
        return institutionService.getInstitution(institutionId);
    }

    @PatchMapping("/{institutionId}")
    @Operation(summary = "Update permitted fields of an institutional profile (ART-67)")
    public InstitutionProfileResponse updateInstitution(
            @PathVariable UUID institutionId,
            @Valid @RequestBody InstitutionRequest request
    ) {
        return institutionService.updateInstitution(institutionId, request);
    }

    @PostMapping("/{institutionId}/representatives")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Assign, update, or revoke a representative permission for a verified institution (FR-GOV-005)")
    public InstitutionRepresentativeResponse setRepresentative(@PathVariable UUID institutionId,
                                                               @Valid @RequestBody InstitutionRepresentativeRequest request) {
        return institutionService.setRepresentative(institutionId, request);
    }

    @GetMapping("/{institutionId}/representatives")
    @Operation(summary = "List representative permissions for a verified institution (FR-GOV-005)")
    public List<InstitutionRepresentativeResponse> listRepresentatives(@PathVariable UUID institutionId) {
        return institutionService.listRepresentatives(institutionId);
    }
}
