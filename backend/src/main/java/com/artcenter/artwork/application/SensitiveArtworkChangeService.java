package com.artcenter.artwork.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.artwork.api.SensitiveArtworkChangeRequest;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.SensitiveArtworkChange;
import com.artcenter.artwork.domain.SensitiveChangeStatus;
import com.artcenter.artwork.domain.SensitiveChangeType;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.artwork.infrastructure.SensitiveArtworkChangeRepository;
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
public class SensitiveArtworkChangeService {
    private final ArtworkRepository artworks;
    private final SensitiveArtworkChangeRepository changes;
    private final CurrentUserPort currentUser;
    private final AuditTrailPort auditTrail;

    public SensitiveArtworkChangeService(ArtworkRepository artworks, SensitiveArtworkChangeRepository changes,
                                         CurrentUserPort currentUser, AuditTrailPort auditTrail) {
        this.artworks = artworks;
        this.changes = changes;
        this.currentUser = currentUser;
        this.auditTrail = auditTrail;
    }

    public SensitiveArtworkChange request(UUID artworkId, SensitiveArtworkChangeRequest request) {
        AuthenticatedUserSummary artist = requireArtist();
        requireOwnedArtwork(artworkId, artist.id());
        String value = request.requestedValue().trim();
        if (request.changeType() == SensitiveChangeType.PRIMARY_IMAGE) validateImageReference(value);
        if (request.changeType() == SensitiveChangeType.AUTHENTICITY
                && !"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_AUTHENTICITY_DECLARATION",
                    "Sensitive authenticity value must be true or false.");
        }
        return changes.save(new SensitiveArtworkChange(UUID.randomUUID(), artworkId, artist.id(),
                request.changeType(), value, request.evidenceReference().trim()));
    }

    @Transactional(readOnly = true)
    public List<SensitiveArtworkChange> myRequests() {
        return changes.findAllByOwnerIdOrderByCreatedAtDesc(currentUser.requireCurrentUser().id());
    }

    @Transactional(readOnly = true)
    public List<SensitiveArtworkChange> reviewQueue(SensitiveChangeStatus status) {
        requireAdmin();
        return changes.findAllByStatusOrderByCreatedAtAsc(status == null ? SensitiveChangeStatus.PENDING : status);
    }

    public SensitiveArtworkChange decide(UUID id, boolean approve, String note) {
        AuthenticatedUserSummary reviewer = requireAdmin();
        SensitiveArtworkChange change = changes.findById(id).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "SENSITIVE_CHANGE_NOT_FOUND", "Sensitive change request not found."));
        try {
            change.decide(reviewer.id(), approve ? SensitiveChangeStatus.APPROVED : SensitiveChangeStatus.REJECTED, note.trim());
        } catch (IllegalStateException exception) {
            throw new DomainException(HttpStatus.CONFLICT, "CHANGE_ALREADY_DECIDED", exception.getMessage());
        }
        if (approve) {
            Artwork artwork = artworks.findById(change.getArtworkId()).orElseThrow(() -> new DomainException(
                    HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found."));
            artwork.applySensitiveChange(change.getChangeType(), change.getRequestedValue());
            artworks.save(artwork);
        }
        auditTrail.record(reviewer.id(), approve ? "SENSITIVE_ARTWORK_CHANGE_APPROVED" : "SENSITIVE_ARTWORK_CHANGE_REJECTED",
                "SENSITIVE_ARTWORK_CHANGE", id.toString(), "PENDING", approve ? "APPROVED" : "REJECTED", note.trim());
        return changes.save(change);
    }

    private Artwork requireOwnedArtwork(UUID artworkId, UUID ownerId) {
        Artwork artwork = artworks.findById(artworkId).orElseThrow(() -> new DomainException(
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

    private AuthenticatedUserSummary requireAdmin() {
        AuthenticatedUserSummary user = currentUser.requireCurrentUser();
        if (!user.hasRole("ADMIN")) throw new DomainException(HttpStatus.FORBIDDEN, "ADMIN_REQUIRED", "An administrator is required to review changes.");
        return user;
    }

    private void validateImageReference(String value) {
        if (value.length() > 500 || !(value.startsWith("/") || value.startsWith("https://") || value.startsWith("http://"))) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_REFERENCE",
                    "Image reference must be a relative path or an HTTP(S) URL of at most 500 characters.");
        }
    }
}
