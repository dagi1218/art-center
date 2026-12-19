package com.artcenter.artwork.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A stored media asset attached to an artwork (ART-37 / FR-AWK-005).
 * Points at the external object via {@code objectKey}; the {@code url} is the
 * provider-internal reference and is never exposed directly to clients.
 */
@Entity
@Table(name = "media_assets")
public class MediaAsset {

    @Id
    private UUID id;

    @Column(name = "artwork_id", nullable = false)
    private UUID artworkId;

    @Column(name = "object_key", nullable = false, length = 500)
    private String objectKey;

    @Column(nullable = false, length = 500)
    private String url;

    @Column(name = "mime_type", nullable = false, length = 100)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected MediaAsset() {
    }

    private MediaAsset(UUID id, UUID artworkId, String objectKey, String url,
                       String mimeType, long sizeBytes) {
        this.id = id;
        this.artworkId = artworkId;
        this.objectKey = objectKey;
        this.url = url;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
    }

    public static MediaAsset of(UUID artworkId, String objectKey, String url,
                                String mimeType, long sizeBytes) {
        return new MediaAsset(UUID.randomUUID(), artworkId, objectKey, url, mimeType, sizeBytes);
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getArtworkId() {
        return artworkId;
    }

    public String getObjectKey() {
        return objectKey;
    }

    public String getUrl() {
        return url;
    }

    public String getMimeType() {
        return mimeType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}