package com.artcenter.artwork.api;

import com.artcenter.artwork.application.ArtworkArchiveService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/artworks")
@Tag(name = "Artworks")
public class ArtworkArchiveController {
    private final ArtworkArchiveService service;
    public ArtworkArchiveController(ArtworkArchiveService service) { this.service = service; }

    @PostMapping("/{artworkId}/archive")
    @Operation(summary = "Archive an eligible artwork without losing its history (ART-39)")
    public ArtworkResponse archive(@PathVariable UUID artworkId) { return service.archive(artworkId); }

    @PostMapping("/{artworkId}/restore")
    @Operation(summary = "Restore an archived artwork to its previous visibility (ART-39)")
    public ArtworkResponse restore(@PathVariable UUID artworkId) { return service.restore(artworkId); }
}
