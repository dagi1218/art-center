package com.artcenter.artwork.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.artwork.api.ArtworkResponse;
import com.artcenter.artwork.api.AuthenticityDeclarationRequest;
import com.artcenter.artwork.api.UpdateSaleAvailabilityRequest;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.ArtworkStatusHistory;
import com.artcenter.artwork.domain.AuctionParticipationStatus;
import com.artcenter.artwork.domain.SaleAvailabilityStatus;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.artwork.infrastructure.ArtworkStatusHistoryRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class ArtworkStatusService {
    private final ArtworkRepository artworks;
    private final ArtworkStatusHistoryRepository history;
    private final CurrentUserPort currentUser;
    private final AuditTrailPort auditTrail;

    public ArtworkStatusService(ArtworkRepository artworks, ArtworkStatusHistoryRepository history,
                                CurrentUserPort currentUser, AuditTrailPort auditTrail) {
        this.artworks = artworks;
        this.history = history;
        this.currentUser = currentUser;
        this.auditTrail = auditTrail;
    }

    public ArtworkResponse updateAuthenticityDeclaration(UUID artworkId, AuthenticityDeclarationRequest request) {
        AuthenticatedUserSummary artist = requireActiveArtist();
        Artwork artwork = requireOwnedArtwork(artworkId, artist.id());
        String previous = artwork.getAuthenticityDeclaration();
        String declaration = request.declaration().trim();
        artwork.updateAuthenticityDeclaration(declaration, trimOrNull(request.evidenceUrl()));
        artworks.save(artwork);
        record(artwork, "AUTHENTICITY_DECLARATION", previous, declaration, artist.id(),
                "Artist-provided declaration; not independently verified.");
        return ArtworkResponse.from(artwork);
    }

    public ArtworkResponse updateSaleAvailability(UUID artworkId, UpdateSaleAvailabilityRequest request) {
        AuthenticatedUserSummary artist = requireActiveArtist();
        Artwork artwork = artworks.findByIdAndArtistIdForUpdate(artworkId, artist.id())
            .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND,
                "ARTWORK_NOT_FOUND", "The requested artwork was not found."));
        String previous = artwork.getCommercialStatus();
        artwork.transitionSaleAvailability(request.status());
        artworks.save(artwork);
        SaleAvailabilityStatus next = request.status();
        String reason = request.reason() == null || request.reason().isBlank()
                ? "Artist updated sale availability." : request.reason().trim();
        record(artwork, "SALE_AVAILABILITY", previous, next.label(), artist.id(), reason);
        return ArtworkResponse.from(artwork);
    }

    /** Called by auction application workflows to keep the artwork's independent auction state in sync. */
    public void transitionAuctionParticipation(UUID artworkId, AuctionParticipationStatus next, String reason) {
        AuthenticatedUserSummary actor = currentUser.requireCurrentUser();
        Artwork artwork = artworks.findById(artworkId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found."));
        if (!artwork.getArtistId().equals(actor.id()) && !actor.hasRole("ADMIN")) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTWORK_FORBIDDEN", "You cannot change another artist's artwork status.");
        }
        transitionAuctionParticipation(artwork, next, actor.id(), reason);
    }

    /** Scheduler-only application hook; the auction's recorded artist must own the artwork. */
    public void transitionAuctionFromSchedule(UUID artworkId, AuctionParticipationStatus next,
                                              UUID auctionArtistId, String reason) {
        Artwork artwork = artworks.findByIdForUpdate(artworkId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found."));
        if (!artwork.getArtistId().equals(auctionArtistId)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTWORK_FORBIDDEN", "The auction artist does not own this artwork.");
        }
        if (next == AuctionParticipationStatus.ACTIVE && !"Available".equals(artwork.getCommercialStatus())) {
            throw new DomainException(HttpStatus.CONFLICT, "ARTWORK_NOT_AVAILABLE",
                    "A reserved or sold artwork cannot activate in an auction.");
        }
        transitionAuctionParticipation(artwork, next, auctionArtistId, reason);
    }

    @Transactional
    public AuctionParticipationStatus cancelAuctionForModeration(UUID artworkId, UUID auctionArtistId, String reason) {
        Artwork artwork = artworks.findByIdForUpdate(artworkId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found."));
        if (!artwork.getArtistId().equals(auctionArtistId)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTWORK_FORBIDDEN",
                    "The auction artist does not own this artwork.");
        }
        AuctionParticipationStatus previous = artwork.getAuctionParticipationStatus();
        transitionAuctionParticipation(artwork, AuctionParticipationStatus.CANCELLED, auctionArtistId, reason);
        return previous;
    }

    @Transactional
    public void restoreAuctionAfterModerationAppeal(
            UUID artworkId, AuctionParticipationStatus previous, UUID auctionArtistId, String reason
    ) {
        Artwork artwork = artworks.findByIdForUpdate(artworkId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found."));
        if (!artwork.getArtistId().equals(auctionArtistId)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTWORK_FORBIDDEN",
                    "The auction artist does not own this artwork.");
        }
        AuctionParticipationStatus old = artwork.getAuctionParticipationStatus();
        artwork.restoreAuctionParticipationAfterModerationAppeal(previous);
        artworks.save(artwork);
        record(artwork, "AUCTION_PARTICIPATION", old.name(), previous.name(), auctionArtistId, reason);
    }

    /** Admin-only lifecycle hook for outage pause/recovery transitions. */
    public void transitionAuctionForAdmin(UUID artworkId, AuctionParticipationStatus next, String reason) {
        AuthenticatedUserSummary actor = currentUser.requireCurrentUser();
        if (!actor.hasRole("ADMIN")) {
            throw new DomainException(HttpStatus.FORBIDDEN, "AUCTION_ADMIN_REQUIRED",
                    "Only administrators can change auction participation during an intervention.");
        }
        Artwork artwork = artworks.findByIdForUpdate(artworkId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found."));
        transitionAuctionParticipation(artwork, next, actor.id(), reason);
    }

    private void transitionAuctionParticipation(Artwork artwork, AuctionParticipationStatus next, UUID actorId, String reason) {
        AuctionParticipationStatus previous = artwork.getAuctionParticipationStatus();
        artwork.transitionAuctionParticipation(next);
        artworks.save(artwork);
        record(artwork, "AUCTION_PARTICIPATION", previous.name(), next.name(), actorId, reason);
    }

    @Transactional(readOnly = true)
    public List<ArtworkStatusHistory> history(UUID artworkId) {
        AuthenticatedUserSummary actor = currentUser.requireCurrentUser();
        Artwork artwork = artworks.findById(artworkId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found."));
        if (!artwork.getArtistId().equals(actor.id()) && !actor.hasRole("ADMIN")) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTWORK_FORBIDDEN", "You cannot view another artist's artwork history.");
        }
        return history.findAllByArtworkIdOrderByCreatedAtAsc(artworkId);
    }

    private void record(Artwork artwork, String dimension, String previous, String next, UUID actor, String reason) {
        history.save(new ArtworkStatusHistory(artwork.getId(), dimension, previous, next, actor, reason));
        auditTrail.record(actor, "ARTWORK_STATUS_CHANGED", "ARTWORK", artwork.getId().toString(), previous, next, reason);
    }

    private Artwork requireOwnedArtwork(UUID id, UUID ownerId) {
        Artwork artwork = artworks.findById(id).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found."));
        if (!artwork.getArtistId().equals(ownerId)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTWORK_FORBIDDEN", "You cannot modify another artist's artwork.");
        }
        return artwork;
    }

    private AuthenticatedUserSummary requireActiveArtist() {
        AuthenticatedUserSummary user = currentUser.requireCurrentUser();
        if (!"ACTIVE".equalsIgnoreCase(user.accountStatus()) || !user.hasRole("ARTIST")) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTIST_APPROVAL_REQUIRED", "An active approved artist role is required.");
        }
        return user;
    }

    private String trimOrNull(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim();
    }
}
