package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.ArtistApplicationHistoryResponse;
import com.artcenter.identity.api.ArtistApplicationRequest;
import com.artcenter.identity.api.ArtistApplicationResponse;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistApplication;
import com.artcenter.identity.domain.ArtistApplicationHistoryEntry;
import com.artcenter.identity.infrastructure.ArtistApplicationHistoryRepository;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Handles artist authorization application submission, status inspection,
 * resubmission after rejection, and immutable history retention (ART-25, ART-29, ART-30).
 */
@Service
public class ArtistApplicationService {

    private final CurrentUserPort currentUserPort;
    private final ArtistApplicationRepository applicationRepository;
    private final ArtistApplicationHistoryRepository historyRepository;
    private final ArtistInvitationService invitationService;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired
    public ArtistApplicationService(
            CurrentUserPort currentUserPort,
            ArtistApplicationRepository applicationRepository,
            ArtistApplicationHistoryRepository historyRepository,
            ArtistInvitationService invitationService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.currentUserPort = currentUserPort;
        this.applicationRepository = applicationRepository;
        this.historyRepository = historyRepository;
        this.invitationService = invitationService;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Backward-compatible constructor for unit tests not exercising history persistence.
     */
    public ArtistApplicationService(
            CurrentUserPort currentUserPort,
            ArtistApplicationRepository applicationRepository,
            ArtistInvitationService invitationService,
            ApplicationEventPublisher eventPublisher
    ) {
        this(currentUserPort, applicationRepository, null, invitationService, eventPublisher);
    }

    @Transactional
    public ArtistApplicationResponse submitApplication(ArtistApplicationRequest request) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();

        if (!user.isContactVerified()) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "CONTACT_VERIFICATION_REQUIRED",
                    "Verified email and phone number are required before applying as an artist."
            );
        }
        if ("SUSPENDED".equalsIgnoreCase(user.accountStatus())
                || "DEACTIVATED".equalsIgnoreCase(user.accountStatus())) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_NOT_ACTIVE",
                    "Your account is not eligible to submit an artist application."
            );
        }
        if (user.hasRole("ARTIST")) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ALREADY_AUTHORIZED_ARTIST",
                    "This account already holds active artist authorization."
            );
        }
        if (applicationRepository.existsByApplicantIdAndStatus(user.id(), ApplicationStatus.PENDING)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "DUPLICATE_PENDING_APPLICATION",
                    "You already have a pending artist application under review."
            );
        }

        List<String> normalizedUrls = normalizePortfolioUrls(request.portfolioUrls());
        String normalizedWebsite = trimToNull(request.websiteUrl());
        if (normalizedWebsite != null) {
            validateHttpUrlOrRelative(normalizedWebsite, "INVALID_WEBSITE_URL",
                    "Website URL must begin with http:// or https://.");
        }

        String normalizedToken = trimToNull(request.invitationToken());
        if (normalizedToken != null) {
            invitationService.validateOrAcceptForApplication(normalizedToken, user);
        }

        // Submitting an application keeps status=PENDING and never grants ARTIST privileges directly.
        ArtistApplication saved = applicationRepository.save(new ArtistApplication(
                UUID.randomUUID(),
                user.id(),
                request.displayName().trim(),
                trimToNull(request.location()),
                request.primaryMedium().trim(),
                normalizedWebsite,
                normalizedUrls,
                request.statement().trim(),
                request.declarationsConfirmed(),
                normalizedToken
        ));

        recordHistory(
                saved.getId(),
                user.id(),
                "SUBMITTED",
                null,
                ApplicationStatus.PENDING.name(),
                "Artist authorization application submitted."
        );

        eventPublisher.publishEvent(new ArtistApplicationSubmittedEvent(
                saved.getId(),
                user.id(),
                user.email(),
                saved.getDisplayName(),
                saved.getSubmittedAt()
        ));

        return ArtistApplicationResponse.from(saved);
    }

    @Transactional
    public ArtistApplicationResponse resubmitApplication(ArtistApplicationRequest request) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();

        if (!user.isContactVerified()) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "CONTACT_VERIFICATION_REQUIRED",
                    "Verified email and phone number are required before resubmitting an artist application."
            );
        }
        if ("SUSPENDED".equalsIgnoreCase(user.accountStatus())
                || "DEACTIVATED".equalsIgnoreCase(user.accountStatus())) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_NOT_ACTIVE",
                    "Your account is not eligible to resubmit an artist application."
            );
        }
        if (user.hasRole("ARTIST")) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ALREADY_AUTHORIZED_ARTIST",
                    "This account already holds active artist authorization."
            );
        }

        ArtistApplication existing = applicationRepository
                .findTopByApplicantIdOrderBySubmittedAtDesc(user.id())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "APPLICATION_NOT_FOUND",
                        "No artist application has been submitted for this account yet."
                ));

        if (existing.getStatus() != ApplicationStatus.REJECTED) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "RESUBMISSION_NOT_ALLOWED",
                    "Only rejected artist applications can be resubmitted."
            );
        }

        List<String> normalizedUrls = normalizePortfolioUrls(request.portfolioUrls());
        String normalizedWebsite = trimToNull(request.websiteUrl());
        if (normalizedWebsite != null) {
            validateHttpUrlOrRelative(normalizedWebsite, "INVALID_WEBSITE_URL",
                    "Website URL must begin with http:// or https://.");
        }

        existing.resubmit(
                request.displayName().trim(),
                trimToNull(request.location()),
                request.primaryMedium().trim(),
                normalizedWebsite,
                normalizedUrls,
                request.statement().trim(),
                request.declarationsConfirmed()
        );
        ArtistApplication saved = applicationRepository.save(existing);

        recordHistory(
                saved.getId(),
                user.id(),
                "RESUBMITTED",
                ApplicationStatus.REJECTED.name(),
                ApplicationStatus.PENDING.name(),
                "Applicant revised and resubmitted rejected application."
        );

        eventPublisher.publishEvent(new ArtistApplicationSubmittedEvent(
                saved.getId(),
                user.id(),
                user.email(),
                saved.getDisplayName(),
                saved.getSubmittedAt()
        ));

        return ArtistApplicationResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public ArtistApplicationResponse getMyApplication() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        ArtistApplication application = applicationRepository
                .findTopByApplicantIdOrderBySubmittedAtDesc(user.id())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "APPLICATION_NOT_FOUND",
                        "No artist application has been submitted for this account yet."
                ));
        return ArtistApplicationResponse.from(application);
    }

    @Transactional(readOnly = true)
    public List<ArtistApplicationHistoryResponse> getMyApplicationHistory() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        ArtistApplication application = applicationRepository
                .findTopByApplicantIdOrderBySubmittedAtDesc(user.id())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "APPLICATION_NOT_FOUND",
                        "No artist application has been submitted for this account yet."
                ));
        return loadHistory(application.getId());
    }

    @Transactional(readOnly = true)
    public List<ArtistApplicationHistoryResponse> getApplicationHistory(UUID applicationId) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        ArtistApplication application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "APPLICATION_NOT_FOUND",
                        "Artist application was not found."
                ));
        boolean isOwner = application.getApplicantId().equals(user.id());
        if (!isOwner && !user.hasRole("ADMIN")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "Only the applicant or an administrator can view this application's history."
            );
        }
        return loadHistory(application.getId());
    }

    private List<ArtistApplicationHistoryResponse> loadHistory(UUID applicationId) {
        if (historyRepository == null) {
            return List.of();
        }
        return historyRepository.findAllByApplicationIdOrderByCreatedAtAsc(applicationId)
                .stream()
                .map(ArtistApplicationHistoryResponse::from)
                .toList();
    }

    private void recordHistory(
            UUID applicationId,
            UUID actorId,
            String action,
            String previousStatus,
            String newStatus,
            String note
    ) {
        if (historyRepository == null) {
            return;
        }
        historyRepository.save(new ArtistApplicationHistoryEntry(
                UUID.randomUUID(),
                applicationId,
                actorId,
                action,
                previousStatus,
                newStatus,
                note
        ));
    }

    private List<String> normalizePortfolioUrls(List<String> rawUrls) {
        List<String> cleaned = rawUrls.stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
        if (cleaned.isEmpty()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "At least one valid portfolio link is required."
            );
        }
        for (String url : cleaned) {
            validateHttpUrlOrRelative(
                    url,
                    "INVALID_PORTFOLIO_URL",
                    "Portfolio URLs must be valid http(s) links or uploaded asset paths."
            );
        }
        return cleaned;
    }

    private void validateHttpUrlOrRelative(String value, String code, String message) {
        if (value.startsWith("/")) {
            return;
        }
        try {
            URI uri = URI.create(value);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if ((!"http".equals(scheme) && !"https".equals(scheme)) || uri.getHost() == null) {
                throw new DomainException(HttpStatus.BAD_REQUEST, code, message);
            }
        } catch (IllegalArgumentException ex) {
            throw new DomainException(HttpStatus.BAD_REQUEST, code, message);
        }
    }

    private String trimToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
