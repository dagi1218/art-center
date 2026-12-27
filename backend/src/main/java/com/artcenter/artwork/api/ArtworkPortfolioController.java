package com.artcenter.artwork.api;

import com.artcenter.artwork.application.ArtworkPortfolioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/artworks")
@Tag(name = "Artworks")
public class ArtworkPortfolioController {
    private final ArtworkPortfolioService service;

    public ArtworkPortfolioController(ArtworkPortfolioService service) { this.service = service; }

    @GetMapping("/mine")
    @Operation(summary = "List the caller's artworks for portfolio management (ART-35)")
    public List<ArtworkResponse> myArtworks() { return service.myArtworks(); }

    @GetMapping("/{artworkId}")
    @Operation(summary = "View a published public artwork (or owner/admin view)")
    public ArtworkResponse getArtwork(@PathVariable UUID artworkId) {
        return service.getArtwork(artworkId);
    }

    @PatchMapping("/{artworkId}")
    @Operation(summary = "Edit ordinary artwork metadata (ART-35)")
    public ArtworkResponse updateMetadata(@PathVariable UUID artworkId,
                                          @Valid @RequestBody UpdateArtworkMetadataRequest request) {
        return service.updateMetadata(artworkId, request);
    }

    @PostMapping("/{artworkId}/publish")
    @Operation(summary = "Publish an eligible portfolio artwork (ART-35)")
    public ArtworkResponse publish(@PathVariable UUID artworkId,
                                   @Valid @RequestBody PublishArtworkRequest request) {
        return service.publish(artworkId, request);
    }
}
