package com.artcenter.artwork.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.artwork.api.ArtworkResponse;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.auction.application.AuctionService;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class ArtworkArchiveService {
    private final ArtworkRepository artworks;
    private final AuctionService auctionService;
    private final CurrentUserPort currentUser;
    private final AuditTrailPort auditTrail;

    public ArtworkArchiveService(ArtworkRepository artworks, AuctionService auctionService,
                                 CurrentUserPort currentUser, AuditTrailPort auditTrail) {
        this.artworks = artworks;
        this.auctionService = auctionService;
        this.currentUser = currentUser;
        this.auditTrail = auditTrail;
    }

    public ArtworkResponse archive(UUID artworkId) {
        AuthenticatedUserSummary artist = requireArtist();
        Artwork artwork = requireOwnedArtwork(artworkId, artist.id());
        ensureNoCommercialCommitment(artwork);
        String previous = artwork.getLifecycleState() + "/" + artwork.getVisibility();
        artwork.archive();
        return saveAndAudit(artwork, artist.id(), "ARTWORK_ARCHIVED", previous, "Artist archived artwork.");
    }

    public ArtworkResponse restore(UUID artworkId) {
        AuthenticatedUserSummary artist = requireArtist();
        Artwork artwork = requireOwnedArtwork(artworkId, artist.id());
        ensureNoCommercialCommitment(artwork);
        if (artwork.getLifecycleState() != LifecycleState.ARCHIVED) {
            throw new DomainException(HttpStatus.CONFLICT, "ARTWORK_NOT_ARCHIVED", "Only archived artwork can be restored.");
        }
        String previous = artwork.getLifecycleState() + "/" + artwork.getVisibility();
        artwork.restore();
        return saveAndAudit(artwork, artist.id(), "ARTWORK_RESTORED", previous, "Artist restored artwork.");
    }

    private ArtworkResponse saveAndAudit(Artwork artwork, UUID actorId, String action, String previous, String reason) {
        String updated = artwork.getLifecycleState() + "/" + artwork.getVisibility();
        Artwork saved = artworks.save(artwork);
        auditTrail.record(actorId, action, "ARTWORK", artwork.getId().toString(), previous, updated, reason);
        return ArtworkResponse.from(saved);
    }

    private void ensureNoCommercialCommitment(Artwork artwork) {
        if (artwork.isAdministrativelyRestricted()) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTWORK_ADMINISTRATIVELY_RESTRICTED",
                    "An administrative restriction prevents archiving or restoring this artwork.");
        }
        if (!"available".equalsIgnoreCase(artwork.getCommercialStatus())) {
            throw new DomainException(HttpStatus.CONFLICT, "ARTWORK_COMMERCIAL_COMMITMENT",
                    "Only artwork with available sale status and no commercial commitment can be archived or restored.");
        }
        if (auctionService.hasActiveCommitment(artwork.getId())) {
            throw new DomainException(HttpStatus.CONFLICT, "ARTWORK_HAS_AUCTION_COMMITMENT",
                    "Resolve the auction commitment before archiving or restoring this artwork.");
        }
    }

    private Artwork requireOwnedArtwork(UUID id, UUID ownerId) {
        Artwork artwork = artworks.findById(id).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found."));
        if (!artwork.getArtistId().equals(ownerId)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTWORK_FORBIDDEN", "You cannot modify another artist's artwork.");
        }
        return artwork;
    }

    private AuthenticatedUserSummary requireArtist() {
        AuthenticatedUserSummary user = currentUser.requireCurrentUser();
        if (!"ACTIVE".equalsIgnoreCase(user.accountStatus()) || !user.hasRole("ARTIST")) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTIST_APPROVAL_REQUIRED", "An active approved artist role is required.");
        }
        return user;
    }
}
