package com.artcenter.artwork.api;

import com.artcenter.artwork.application.ArtworkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints for artist artwork records (ART-3, FR-AWK-001).
 */
@RestController
@RequestMapping("/api/v1/artworks")
@Tag(name = "Artworks", description = "Artist artwork records")
public class ArtworkController {

    private final ArtworkService artworkService;

    public ArtworkController(ArtworkService artworkService) {
        this.artworkService = artworkService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a draft artwork as an approved artist (ART-3)")
    public ArtworkResponse createDraft(@Valid @RequestBody CreateArtworkRequest request) {
        return artworkService.createDraft(request);
    }
}