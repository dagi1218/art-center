package com.artcenter.artwork.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.artwork.api.ArtworkResponse;
import com.artcenter.artwork.api.PublishArtworkRequest;
import com.artcenter.artwork.api.UpdateArtworkMetadataRequest;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class ArtworkPortfolioService {
    private final ArtworkRepository artworks;
    private final CurrentUserPort currentUser;
    private final AuditTrailPort auditTrail;

    public ArtworkPortfolioService(ArtworkRepository artworks, CurrentUserPort currentUser, AuditTrailPort auditTrail) {
        this.artworks = artworks;
        this.currentUser = currentUser;
        this.auditTrail = auditTrail;
    }

    public ArtworkResponse updateMetadata(UUID artworkId, UpdateArtworkMetadataRequest request) {
        AuthenticatedUserSummary artist = requireArtist();
        Artwork artwork = requireOwnedArtwork(artworkId, artist.id());
        if (artwork.getLifecycleState() == LifecycleState.ARCHIVED) {
            throw new DomainException(HttpStatus.CONFLICT, "ARTWORK_ARCHIVED", "Restore the artwork before editing it.");
        }
        LocalDate date = request.creationDate();
        if (date != null && (date.getYear() < 1900 || date.getYear() > 2100 || date.isAfter(LocalDate.now()))) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_ARTWORK_DATE",
                    "Creation date must be between 1900 and 2100 and cannot be in the future.");
        }
        Set<String> tags = request.tags() == null ? Set.of() : request.tags().stream()
                .map(tag -> tag.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (tags.size() > 10 || tags.stream().anyMatch(tag -> tag.isBlank() || tag.length() > 40)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_ARTWORK_TAGS",
                    "Artwork must have at most 10 non-empty tags of 40 characters or fewer.");
        }
        artwork.updateMetadata(request.title().trim(), trimOrNull(request.description()), tags,
                request.medium().trim(), request.dimensions().trim(), date);
        return ArtworkResponse.from(artworks.save(artwork));
    }

    @Transactional(readOnly = true)
    public List<ArtworkResponse> myArtworks() {
        AuthenticatedUserSummary artist = requireArtist();
        return artworks.findAllByArtistIdOrderByUpdatedAtDesc(artist.id()).stream()
                .map(ArtworkResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ArtworkResponse getArtwork(UUID artworkId) {
        Artwork artwork = artworks.findById(artworkId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found."));
        boolean publiclyVisible = artwork.getLifecycleState() == LifecycleState.PUBLISHED
                && artwork.getVisibility() == Visibility.PUBLIC
                && !artwork.isModerationRestricted()
                && !artwork.isAdministrativelyRestricted();
        if (!publiclyVisible) {
            boolean authorized = currentUser.findCurrentUser()
                    .map(user -> artwork.getArtistId().equals(user.id()) || user.hasRole("ADMIN"))
                    .orElse(false);
            if (!authorized) {
                throw new DomainException(HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found.");
            }
        }
        return ArtworkResponse.from(artwork);
    }

    public ArtworkResponse publish(UUID artworkId, PublishArtworkRequest request) {
        AuthenticatedUserSummary artist = requireArtist();
        Artwork artwork = requireOwnedArtwork(artworkId, artist.id());
        String previous = artwork.getLifecycleState() + "/" + artwork.getVisibility();
        Visibility visibility = request.visibility();
        artwork.publish(visibility);
        String updated = artwork.getLifecycleState() + "/" + artwork.getVisibility();
        auditTrail.record(artist.id(), "ARTWORK_PUBLISHED", "ARTWORK", artworkId.toString(), previous, updated,
                "Artist published portfolio artwork.");
        return ArtworkResponse.from(artworks.save(artwork));
    }

    private Artwork requireOwnedArtwork(UUID artworkId, UUID artistId) {
        Artwork artwork = artworks.findById(artworkId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found."));
        if (!artwork.getArtistId().equals(artistId)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTWORK_FORBIDDEN",
                    "You cannot modify another artist's artwork.");
        }
        return artwork;
    }

    private AuthenticatedUserSummary requireArtist() {
        AuthenticatedUserSummary user = currentUser.requireCurrentUser();
        if (!"ACTIVE".equalsIgnoreCase(user.accountStatus()) || !user.hasRole("ARTIST")) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTIST_APPROVAL_REQUIRED",
                    "An active approved artist role is required.");
        }
        return user;
    }

    private String trimOrNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
