package com.artcenter.artwork.api;

import com.artcenter.artwork.application.ArtworkAdministrativeRestrictionService;
import com.artcenter.artwork.domain.Artwork;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/artworks")
@Tag(name = "Artworks")
public class ArtworkAdministrativeRestrictionController {
    private final ArtworkAdministrativeRestrictionService service;

    public ArtworkAdministrativeRestrictionController(ArtworkAdministrativeRestrictionService service) {
        this.service = service;
    }

    @PutMapping("/{artworkId}/restriction")
    @Operation(summary = "Set or clear an administrative artwork restriction (ART-9, ART-39)")
    public ArtworkResponse setRestriction(@PathVariable UUID artworkId,
                                          @Valid @RequestBody ArtworkAdministrativeRestrictionRequest request) {
        return ArtworkResponse.from(service.setRestriction(artworkId, request));
    }
}
