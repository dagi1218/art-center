package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.artwork.application.ArtworkDraftPort;
import com.artcenter.artwork.application.ArtworkDraftView;
import com.artcenter.artwork.application.CreatePrivateDraftCommand;
import com.artcenter.artwork.application.UpdatePrivateDraftCommand;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.ArtistApplicationResponse;
import com.artcenter.identity.api.PendingArtistWorkspaceResponse;
import com.artcenter.identity.api.PrivateDraftRequest;
import com.artcenter.identity.api.UpdatePendingApplicationRequest;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistApplication;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Coordinates the restricted pending-artist workspace, editable application updates,
 * and private artwork draft staging before formal artist authorization (ART-27, FR-ART-002).
 */
@Service
@Transactional
public class PendingArtistWorkspaceService {

    private final ArtistApplicationRepository applicationRepository;
    private final ArtworkDraftPort artworkDraftPort;
    private final CurrentUserPort currentUserPort;
    private final AuditTrailPort auditTrailPort;

    public PendingArtistWorkspaceService(
            ArtistApplicationRepository applicationRepository,
            ArtworkDraftPort artworkDraftPort,
            CurrentUserPort currentUserPort,
            AuditTrailPort auditTrailPort
    ) {
        this.applicationRepository = applicationRepository;
        this.artworkDraftPort = artworkDraftPort;
        this.currentUserPort = currentUserPort;
        this.auditTrailPort = auditTrailPort;
    }

    @Transactional(readOnly = true)
    public PendingArtistWorkspaceResponse getMyWorkspace() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        ArtistApplication pendingApp = requirePendingApplicationForApplicant(user.id());
        List<ArtworkDraftView> drafts = artworkDraftPort.findPrivateDraftsByArtist(user.id());
        return new PendingArtistWorkspaceResponse(
                ArtistApplicationResponse.from(pendingApp),
                drafts,
                false,
                false
        );
    }

    @Transactional(readOnly = true)
    public PendingArtistWorkspaceResponse getWorkspaceForApplicant(UUID applicantId) {
        AuthenticatedUserSummary actor = currentUserPort.requireCurrentUser();
        boolean isOwner = actor.id().equals(applicantId);
        boolean isAdmin = actor.hasRole("ADMIN");

        if (!isOwner && !isAdmin) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "WORKSPACE_FORBIDDEN",
                    "You do not have permission to view another applicant's pending workspace."
            );
        }

        ArtistApplication pendingApp = isOwner
                ? requirePendingApplicationForApplicant(applicantId)
                : applicationRepository.findByApplicantIdAndStatus(applicantId, ApplicationStatus.PENDING)
                        .orElseThrow(() -> new DomainException(
                                HttpStatus.NOT_FOUND,
                                "PENDING_APPLICATION_NOT_FOUND",
                                "No pending artist application was found for this applicant."
                        ));

        List<ArtworkDraftView> drafts = artworkDraftPort.findPrivateDraftsByArtist(applicantId);
        return new PendingArtistWorkspaceResponse(
                ArtistApplicationResponse.from(pendingApp),
                drafts,
                false,
                !isOwner
        );
    }

    public ArtistApplicationResponse updatePendingApplication(UpdatePendingApplicationRequest request) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        ArtistApplication pendingApp = requirePendingApplicationForApplicant(user.id());

        String normalizedWebsite = normalizeOptionalHttpUrl(request.websiteUrl(), "Website URL");
        List<String> normalizedPortfolioUrls = normalizePortfolioUrls(request.portfolioUrls());

        pendingApp.updatePendingDetails(
                request.displayName().trim(),
                trimToNull(request.location()),
                request.primaryMedium().trim(),
                normalizedWebsite,
                normalizedPortfolioUrls,
                request.statement().trim()
        );

        ArtistApplication saved = applicationRepository.save(pendingApp);
        auditTrailPort.record(
                user.id(),
                "ARTIST_APPLICATION_UPDATED",
                "artist_application",
                saved.getId().toString(),
                ApplicationStatus.PENDING.name(),
                ApplicationStatus.PENDING.name(),
                "Pending applicant updated professional application details."
        );
        return ArtistApplicationResponse.from(saved);
    }

    public ArtworkDraftView createPrivateDraft(PrivateDraftRequest request) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        ArtistApplication pendingApp = requirePendingApplicationForApplicant(user.id());
        rejectPublicationAttempt(request.lifecycleState(), request.visibility());

        ArtworkDraftView created = artworkDraftPort.createPrivateDraft(new CreatePrivateDraftCommand(
                user.id(),
                pendingApp.getDisplayName(),
                request.title(),
                request.medium(),
                request.dimensions(),
                request.year(),
                request.priceEtb(),
                request.category(),
                request.description(),
                request.imageUrl(),
                Boolean.TRUE.equals(request.authenticityConfirmed())
        ));

        auditTrailPort.record(
                user.id(),
                "PRIVATE_ARTWORK_DRAFT_CREATED",
                "artwork",
                created.id().toString(),
                null,
                "DRAFT:PRIVATE",
                created.title()
        );
        return created;
    }

    public ArtworkDraftView updatePrivateDraft(UUID draftId, PrivateDraftRequest request) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        ArtistApplication pendingApp = requirePendingApplicationForApplicant(user.id());
        rejectPublicationAttempt(request.lifecycleState(), request.visibility());

        ArtworkDraftView updated = artworkDraftPort.updatePrivateDraft(new UpdatePrivateDraftCommand(
                draftId,
                user.id(),
                pendingApp.getDisplayName(),
                request.title(),
                request.medium(),
                request.dimensions(),
                request.year(),
                request.priceEtb(),
                request.category(),
                request.description(),
                request.imageUrl(),
                request.authenticityConfirmed()
        ));

        auditTrailPort.record(
                user.id(),
                "PRIVATE_ARTWORK_DRAFT_UPDATED",
                "artwork",
                updated.id().toString(),
                "DRAFT:PRIVATE",
                "DRAFT:PRIVATE",
                updated.title()
        );
        return updated;
    }

    public void deletePrivateDraft(UUID draftId) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        requirePendingApplicationForApplicant(user.id());

        artworkDraftPort.deletePrivateDraft(draftId, user.id());
        auditTrailPort.record(
                user.id(),
                "PRIVATE_ARTWORK_DRAFT_DELETED",
                "artwork",
                draftId.toString(),
                "DRAFT:PRIVATE",
                "DELETED",
                "Pending applicant deleted private artwork draft."
        );
    }

    private ArtistApplication requirePendingApplicationForApplicant(UUID applicantId) {
        return applicationRepository.findByApplicantIdAndStatus(applicantId, ApplicationStatus.PENDING)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.FORBIDDEN,
                        "PENDING_WORKSPACE_FORBIDDEN",
                        "Pending artist workspace is restricted to accounts with an active PENDING artist application."
                ));
    }

    private void rejectPublicationAttempt(String lifecycleState, String visibility) {
        if (lifecycleState != null && !lifecycleState.isBlank()
                && !"DRAFT".equalsIgnoreCase(lifecycleState.trim())) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "PUBLICATION_FORBIDDEN",
                    "Pending applicants cannot publish artworks before formal approval."
            );
        }
        if (visibility != null && !visibility.isBlank()
                && !"PRIVATE".equalsIgnoreCase(visibility.trim())) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "PUBLICATION_FORBIDDEN",
                    "Pending workspace drafts must remain PRIVATE until artist approval."
            );
        }
    }

    private List<String> normalizePortfolioUrls(List<String> urls) {
        if (urls == null || urls.isEmpty()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PORTFOLIO_URLS",
                    "At least one portfolio URL is required."
            );
        }
        return urls.stream()
                .map(this::normalizePortfolioUrl)
                .toList();
    }

    private String normalizePortfolioUrl(String rawUrl) {
        String trimmed = trimToNull(rawUrl);
        if (trimmed == null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_URL", "Portfolio URL must not be blank.");
        }
        if (trimmed.startsWith("/")) {
            return trimmed;
        }
        return normalizeHttpUrl(trimmed, "Portfolio URL");
    }

    private String normalizeOptionalHttpUrl(String rawUrl, String fieldLabel) {
        String trimmed = trimToNull(rawUrl);
        if (trimmed == null) {
            return null;
        }
        return normalizeHttpUrl(trimmed, fieldLabel);
    }

    private String normalizeHttpUrl(String rawUrl, String fieldLabel) {
        String trimmed = trimToNull(rawUrl);
        if (trimmed == null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_URL", fieldLabel + " must not be blank.");
        }
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException ex) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_URL", fieldLabel + " must be a valid URL.");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if ((!"http".equals(scheme) && !"https".equals(scheme))
                || uri.getHost() == null || uri.getHost().isBlank()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_URL",
                    fieldLabel + " must start with http:// or https://."
            );
        }
        return trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
