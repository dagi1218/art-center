package com.artcenter.artwork.api;

import com.artcenter.artwork.domain.MediaAsset;

import java.util.UUID;

/**
 * Response for the ART-37 media endpoints. {@code url} is a backend-relative
 * proxy URL so draft media access is always authorized server-side.
 */
public record MediaAssetResponse(
        UUID id,
        String url,
        String mimeType,
        long sizeBytes
) {
    public static MediaAssetResponse of(MediaAsset asset, UUID artworkId) {
        return new MediaAssetResponse(
                asset.getId(),
                "/api/v1/artworks/" + artworkId + "/media/" + asset.getId(),
                asset.getMimeType(),
                asset.getSizeBytes()
        );
    }
}