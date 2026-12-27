package com.artcenter.artwork.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.auction.application.AuctionService;
import com.artcenter.artwork.api.CreateArtworkSubmissionRequest;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.ArtworkReviewStatus;
import com.artcenter.artwork.domain.ArtworkSubmission;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.artwork.infrastructure.ArtworkSubmissionRepository;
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
public class ArtworkSubmissionService {
    private final ArtworkRepository artworks;
    private final ArtworkSubmissionRepository submissions;
    private final CurrentUserPort currentUser;
    private final AuditTrailPort auditTrail;
    private final AuctionService auctionService;

    public ArtworkSubmissionService(ArtworkRepository artworks, ArtworkSubmissionRepository submissions,
                                    CurrentUserPort currentUser, AuditTrailPort auditTrail, AuctionService auctionService) {
        this.artworks = artworks;
        this.submissions = submissions;
        this.currentUser = currentUser;
        this.auditTrail = auditTrail;
        this.auctionService = auctionService;
    }

    public ArtworkSubmission submit(UUID artworkId, CreateArtworkSubmissionRequest request) {
        AuthenticatedUserSummary artist = requireArtist();
        Artwork artwork = requireOwnedArtwork(artworkId, artist.id());
        if (artwork.getLifecycleState() == LifecycleState.ARCHIVED
                || artwork.getLifecycleState() != LifecycleState.PUBLISHED
                || artwork.getVisibility() == Visibility.PRIVATE) {
            throw new DomainException(HttpStatus.CONFLICT, "ARTWORK_NOT_ELIGIBLE_FOR_SUBMISSION",
                    "Only published, non-private artworks can be submitted.");
        }
        validateTarget(request);
        ArtworkSubmission submission = new ArtworkSubmission(UUID.randomUUID(), artworkId, artist.id(), request.type(),
                request.targetReference().trim(), request.details().trim());
        return submissions.save(submission);
    }

    private void validateTarget(CreateArtworkSubmissionRequest request) {
        UUID targetId;
        try {
            targetId = UUID.fromString(request.targetReference().trim());
        } catch (IllegalArgumentException exception) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_SUBMISSION_TARGET",
                    "Submission target must be a valid auction or exhibition call ID.");
        }
        if (request.type() == com.artcenter.artwork.domain.ArtworkSubmissionType.AUCTION
                && !auctionService.isEligibleSubmissionTarget(targetId)) {
            throw new DomainException(HttpStatus.CONFLICT, "SUBMISSION_TARGET_INELIGIBLE",
                    "The auction does not exist or is not accepting submissions.");
        }
    }

    @Transactional(readOnly = true)
    public List<ArtworkSubmission> mySubmissions() {
        return submissions.findAllByOwnerIdOrderByCreatedAtDesc(currentUser.requireCurrentUser().id());
    }

    @Transactional(readOnly = true)
    public List<ArtworkSubmission> submissionsForReview(ArtworkReviewStatus status) {
        requireAdmin();
        return submissions.findAllByStatusOrderByCreatedAtAsc(status == null ? ArtworkReviewStatus.PENDING : status);
    }

    public ArtworkSubmission decide(UUID id, boolean approve, String note) {
        AuthenticatedUserSummary reviewer = requireAdmin();
        ArtworkSubmission submission = submissions.findById(id).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "ARTWORK_SUBMISSION_NOT_FOUND", "Submission not found."));
        try {
            submission.decide(reviewer.id(), approve ? ArtworkReviewStatus.APPROVED : ArtworkReviewStatus.REJECTED, note.trim());
        } catch (IllegalStateException exception) {
            throw new DomainException(HttpStatus.CONFLICT, "SUBMISSION_ALREADY_DECIDED", exception.getMessage());
        }
        auditTrail.record(reviewer.id(), approve ? "ARTWORK_SUBMISSION_APPROVED" : "ARTWORK_SUBMISSION_REJECTED",
                "ARTWORK_SUBMISSION", id.toString(), "PENDING", approve ? "APPROVED" : "REJECTED", note.trim());
        return submissions.save(submission);
    }

    private Artwork requireOwnedArtwork(UUID id, UUID ownerId) {
        Artwork artwork = artworks.findById(id).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "Artwork not found."));
        if (!artwork.getArtistId().equals(ownerId)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTWORK_FORBIDDEN", "You cannot submit another artist's artwork.");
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
        if (!user.hasRole("ADMIN")) throw new DomainException(HttpStatus.FORBIDDEN, "ADMIN_REQUIRED", "An administrator is required to review submissions.");
        return user;
    }
}
