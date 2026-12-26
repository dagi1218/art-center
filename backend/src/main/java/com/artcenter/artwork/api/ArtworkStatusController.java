package com.artcenter.artwork.api;

import com.artcenter.artwork.application.ArtworkStatusService;
import com.artcenter.artwork.domain.ArtworkStatusHistory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/artworks")
@Tag(name = "Artworks")
public class ArtworkStatusController {
    private final ArtworkStatusService service;
    public ArtworkStatusController(ArtworkStatusService service) { this.service = service; }

    @PutMapping("/{artworkId}/authenticity-declaration")
    @Operation(summary = "Update an artist-provided authenticity declaration (ART-40)")
    public ArtworkResponse updateAuthenticityDeclaration(@PathVariable UUID artworkId,
                                                         @Valid @RequestBody AuthenticityDeclarationRequest request) {
        return service.updateAuthenticityDeclaration(artworkId, request);
    }

    @PutMapping("/{artworkId}/sale-availability")
    @Operation(summary = "Change artwork sale availability without changing portfolio or auction status (ART-40)")
    public ArtworkResponse updateSaleAvailability(@PathVariable UUID artworkId,
                                                  @Valid @RequestBody UpdateSaleAvailabilityRequest request) {
        return service.updateSaleAvailability(artworkId, request);
    }

    @GetMapping("/{artworkId}/status-history")
    @Operation(summary = "View artwork status history (ART-40)")
    public List<ArtworkStatusHistory> history(@PathVariable UUID artworkId) { return service.history(artworkId); }
}
