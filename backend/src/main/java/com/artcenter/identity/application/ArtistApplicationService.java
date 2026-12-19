package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.ArtistApplicationRequest;
import com.artcenter.identity.api.ArtistApplicationResponse;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistApplication;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Handles artist authorization application submission and applicant status inspection (ART-25).
 */
@Service
public class ArtistApplicationService {

    private final CurrentUserPort currentUserPort;
    private final ArtistApplicationRepository applicationRepository;
    private final ArtistInvitationService invitationService;
    private final ApplicationEventPublisher eventPublisher;

    public ArtistApplicationService(
            CurrentUserPort currentUserPort,
            ArtistApplicationRepository applicationRepository,
            ArtistInvitationService invitationService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.currentUserPort = currentUserPort;
        this.applicationRepository = applicationRepository;
        this.invitationService = invitationService;
        this.eventPublisher = eventPublisher;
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
