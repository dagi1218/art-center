package com.artcenter.artwork.application;

import com.artcenter.artwork.api.MediaAssetResponse;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.MediaAsset;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.artwork.infrastructure.MediaAssetRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.MediaStorageException;
import com.artcenter.common.ports.MediaStoragePort;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

/**
 * Orchestrates ART-37 media uploads and authorized retrieval for artworks.
 *
 * <p>Upload order is deliberate: validate → store to provider → persist. A provider
 * failure must never leave a database row behind, and a database failure after a
 * successful store triggers a best-effort compensating delete of the stored object.</p>
 */
@Service
@Transactional
public class ArtworkMediaService {

    private static final String MEDIA_FOLDER = "artworks";

    private final ArtworkRepository artworkRepository;
    private final MediaAssetRepository mediaAssetRepository;
    private final MediaStoragePort mediaStoragePort;
    private final MediaFileValidator mediaFileValidator;
    private final CurrentUserPort currentUserPort;
    private final ArtworkVisibilityPolicy visibilityPolicy;

    public ArtworkMediaService(
            ArtworkRepository artworkRepository,
            MediaAssetRepository mediaAssetRepository,
            MediaStoragePort mediaStoragePort,
            MediaFileValidator mediaFileValidator,
            CurrentUserPort currentUserPort,
            ArtworkVisibilityPolicy visibilityPolicy
    ) {
        this.artworkRepository = artworkRepository;
        this.mediaAssetRepository = mediaAssetRepository;
        this.mediaStoragePort = mediaStoragePort;
        this.mediaFileValidator = mediaFileValidator;
        this.currentUserPort = currentUserPort;
        this.visibilityPolicy = visibilityPolicy;
    }

    /**
     * Uploads a validated image for the given artwork and attaches it as the artwork's media.
     */
    public MediaAssetResponse upload(UUID artworkId, MultipartFile file) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        if (!user.hasRole("ARTIST")) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTIST_APPROVAL_REQUIRED",
                    "Only approved artists can upload artwork media.");
        }
        if (file == null || file.isEmpty()) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_MEDIA_CONTENT",
                    "The uploaded file is empty.");
        }

        Artwork artwork = artworkRepository.findById(artworkId)
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND",
                        "Artwork not found."));
        if (!artwork.getArtistId().equals(user.id())) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTWORK_NOT_OWNED",
                    "You can only add media to your own artwork.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_MEDIA_CONTENT",
                    "The uploaded file could not be read.");
        }

        String mimeType = mediaFileValidator.validate(file.getOriginalFilename(), file.getContentType(), bytes);

        MediaStoragePort.StoredMedia stored;
        try {
            stored = mediaStoragePort.store(MEDIA_FOLDER + "/" + artworkId,
                    file.getOriginalFilename(), mimeType, bytes);
        } catch (MediaStorageException ex) {
            throw new DomainException(HttpStatus.BAD_GATEWAY, "MEDIA_UPLOAD_FAILED",
                    "The media storage provider could not store the file. Please try again.");
        }

        try {
            MediaAsset asset = MediaAsset.of(artworkId, stored.objectKey(), stored.url(), mimeType, stored.sizeBytes());
            MediaAsset saved = mediaAssetRepository.save(asset);
            artwork.assignImageUrl(proxyUrl(artworkId, saved.getId()));
            artworkRepository.save(artwork);
            return MediaAssetResponse.of(saved, artworkId);
        } catch (RuntimeException ex) {
            // Database failure after a successful provider store: compensate to avoid an orphaned object.
            mediaStoragePort.delete(stored.objectKey());
            throw ex;
        }
    }

    /**
     * Streams the stored bytes for an asset after authorization. Public and unlisted
     * published media is readable by direct link; draft, private, archived, and
     * restricted media is readable by the owning artist or an ADMIN only.
     */
    @Transactional(readOnly = true)
    public DownloadedMedia download(UUID artworkId, UUID assetId) {
        Artwork artwork = artworkRepository.findById(artworkId)
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND",
                        "Artwork not found."));

        MediaAsset asset = mediaAssetRepository.findByIdAndArtworkId(assetId, artworkId)
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND",
                        "Media asset not found."));

        enforceReadAccess(artwork);

        try {
            byte[] bytes = mediaStoragePort.load(asset.getObjectKey());
            return new DownloadedMedia(bytes, asset.getMimeType());
        } catch (MediaStorageException ex) {
            throw new DomainException(HttpStatus.BAD_GATEWAY, "MEDIA_LOAD_FAILED",
                    "The media storage provider could not serve the file. Please try again.");
        }
    }

    private void enforceReadAccess(Artwork artwork) {
        if (visibilityPolicy.isDirectlyAccessible(artwork)) {
            return;
        }
        boolean privateOrDraft = artwork.getVisibility() == com.artcenter.artwork.domain.Visibility.PRIVATE
                || artwork.getLifecycleState() == com.artcenter.artwork.domain.LifecycleState.DRAFT;
        AuthenticatedUserSummary user;
        try {
            user = currentUserPort.requireCurrentUser();
        } catch (DomainException ex) {
            if (privateOrDraft) {
                throw new DomainException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                        "Authentication is required to view private artwork media.");
            }
            throw new DomainException(HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found.");
        }
        if (artwork.getArtistId().equals(user.id()) || user.hasRole("ADMIN")) {
            return;
        }
        if (privateOrDraft || visibilityPolicy.isRestricted(artwork)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTWORK_NOT_OWNED",
                    "You do not have permission to view this artwork's media.");
        }
        throw new DomainException(HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found.");
    }

    private static String proxyUrl(UUID artworkId, UUID assetId) {
        return "/api/v1/artworks/" + artworkId + "/media/" + assetId;
    }

    /** Returned bytes and their content type for the download endpoint. */
    public record DownloadedMedia(byte[] bytes, String contentType) {
    }
}