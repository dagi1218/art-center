package com.artcenter.artwork.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.artwork.api.ArtworkAdministrativeRestrictionRequest;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class ArtworkAdministrativeRestrictionService {
    private final ArtworkRepository artworks;
    private final CurrentUserPort currentUser;
    private final AuditTrailPort auditTrail;

    public ArtworkAdministrativeRestrictionService(ArtworkRepository artworks, CurrentUserPort currentUser,
                                                   AuditTrailPort auditTrail) {
        this.artworks = artworks;
        this.currentUser = currentUser;
        this.auditTrail = auditTrail;
    }

    public Artwork setRestriction(UUID artworkId, ArtworkAdministrativeRestrictionRequest request) {
        AuthenticatedUserSummary actor = currentUser.requireCurrentUser();
        if (!actor.hasRole("ADMIN")) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ADMIN_REQUIRED", "An administrator is required to change artwork restrictions.");
        }
        Artwork artwork = artworks.findById(artworkId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found."));
        String reason = request.reason() == null ? null : request.reason().trim();
        try {
            artwork.setAdministrativeRestriction(request.restricted(), reason);
        } catch (IllegalArgumentException exception) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "RESTRICTION_REASON_REQUIRED", exception.getMessage());
        }
        Artwork saved = artworks.save(artwork);
        auditTrail.record(actor.id(), request.restricted() ? "ARTWORK_RESTRICTED" : "ARTWORK_RESTRICTION_REMOVED",
                "ARTWORK", artworkId.toString(), Boolean.toString(!request.restricted()),
                Boolean.toString(request.restricted()), reason == null ? "Administrative restriction removed." : reason);
        return saved;
    }
}
