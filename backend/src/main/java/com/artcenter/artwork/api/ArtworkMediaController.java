package com.artcenter.artwork.api;

import com.artcenter.artwork.application.ArtworkMediaService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/**
 * ART-37 media endpoints: upload a validated image and download it through the backend
 * so authorization and visibility rules are always enforced server-side.
 */
@RestController
@RequestMapping("/api/v1/artworks/{artworkId}/media")
public class ArtworkMediaController {

    private final ArtworkMediaService artworkMediaService;

    public ArtworkMediaController(ArtworkMediaService artworkMediaService) {
        this.artworkMediaService = artworkMediaService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MediaAssetResponse> upload(
            @PathVariable UUID artworkId,
            @RequestPart("file") MultipartFile file
    ) {
        MediaAssetResponse response = artworkMediaService.upload(artworkId, file);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{assetId}")
    public ResponseEntity<byte[]> download(
            @PathVariable UUID artworkId,
            @PathVariable UUID assetId
    ) {
        ArtworkMediaService.DownloadedMedia media = artworkMediaService.download(artworkId, assetId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=60")
                .contentType(MediaType.parseMediaType(media.contentType()))
                .body(media.bytes());
    }
}