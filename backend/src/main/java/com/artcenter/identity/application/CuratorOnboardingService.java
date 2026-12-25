package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.CuratorApplicationRequest;
import com.artcenter.identity.api.CuratorApplicationResponse;
import com.artcenter.identity.api.CuratorInvitationRequest;
import com.artcenter.identity.api.CuratorInvitationResponse;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.CuratorApplication;
import com.artcenter.identity.domain.CuratorInvitation;
import com.artcenter.identity.domain.InvitationStatus;
import com.artcenter.identity.infrastructure.CuratorApplicationRepository;
import com.artcenter.identity.infrastructure.CuratorInvitationRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Handles Curator authorization applications and admin invitations (ART-65, FR-GOV-001).
 * Neither submitting an application nor accepting an invitation grants CURATOR privileges directly.
 */
@Service
public class CuratorOnboardingService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Duration INVITATION_LIFETIME = Duration.ofDays(14);

    private final CurrentUserPort currentUserPort;
    private final CuratorApplicationRepository applicationRepository;
    private final CuratorInvitationRepository invitationRepository;
    private final AuditTrailPort auditTrailPort;
    private final ApplicationEventPublisher eventPublisher;

    public CuratorOnboardingService(
            CurrentUserPort currentUserPort,
            CuratorApplicationRepository applicationRepository,
            CuratorInvitationRepository invitationRepository,
            AuditTrailPort auditTrailPort,
            ApplicationEventPublisher eventPublisher
    ) {
        this.currentUserPort = currentUserPort;
        this.applicationRepository = applicationRepository;
        this.invitationRepository = invitationRepository;
        this.auditTrailPort = auditTrailPort;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public CuratorApplicationResponse submitApplication(CuratorApplicationRequest request) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        requireVerifiedActiveUser(user, "submitting a curator application");

        if (user.hasRole("CURATOR")) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ALREADY_AUTHORIZED_CURATOR",
                    "This account already holds active curator authorization."
            );
        }
        if (applicationRepository.existsByApplicantIdAndStatus(user.id(), ApplicationStatus.PENDING)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "DUPLICATE_PENDING_CURATOR_APPLICATION",
                    "You already have a pending curator application under review."
            );
        }

        List<String> normalizedUrls = normalizePortfolioUrls(request.portfolioUrls());
        String normalizedToken = trimToNull(request.invitationToken());
        if (normalizedToken != null) {
            validateOrAcceptInvitation(normalizedToken, user);
        }

        CuratorApplication saved = applicationRepository.save(new CuratorApplication(
                UUID.randomUUID(),
                user.id(),
                request.curatorialBio().trim(),
                trimToNull(request.affiliatedInstitution()),
                normalizedUrls,
                normalizedToken
        ));

        auditTrailPort.record(
                user.id(),
                "CURATOR_APPLICATION_SUBMITTED",
                "curator_application",
                saved.getId().toString(),
                null,
                ApplicationStatus.PENDING.name(),
                normalizedToken == null ? "Direct curator application." : "Submitted with admin invitation."
        );

        eventPublisher.publishEvent(new CuratorApplicationSubmittedEvent(
                saved.getId(),
                user.id(),
                user.email(),
                saved.getSubmittedAt()
        ));

        return CuratorApplicationResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public CuratorApplicationResponse getMyApplication() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        CuratorApplication application = applicationRepository
                .findTopByApplicantIdOrderBySubmittedAtDesc(user.id())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "CURATOR_APPLICATION_NOT_FOUND",
                        "No curator application has been submitted for this account yet."
                ));
        return CuratorApplicationResponse.from(application);
    }

    @Transactional(readOnly = true)
    public Page<CuratorApplicationResponse> listApplicationsForReview(String statusFilter, int page, int size) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        if (!user.hasRole("ADMIN")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ADMIN_REQUIRED",
                    "Administrator authorization is required to view curator applications."
            );
        }
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        PageRequest pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "submittedAt"));
        if (statusFilter == null || statusFilter.isBlank() || "ALL".equalsIgnoreCase(statusFilter)) {
            return applicationRepository.findAll(pageable).map(CuratorApplicationResponse::from);
        }
        try {
            ApplicationStatus status = ApplicationStatus.valueOf(statusFilter.trim().toUpperCase(Locale.ROOT));
            return applicationRepository.findByStatus(status, pageable).map(CuratorApplicationResponse::from);
        } catch (IllegalArgumentException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_STATUS_FILTER",
                    "Status must be ALL, PENDING, APPROVED, or REJECTED."
            );
        }
    }

    @Transactional
    public CuratorInvitationResponse issueInvitation(CuratorInvitationRequest request) {
        AuthenticatedUserSummary admin = currentUserPort.requireCurrentUser();
        if (!admin.hasRole("ADMIN")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ADMIN_REQUIRED",
                    "Only administrators can issue curator invitations."
            );
        }

        String normalizedEmail = request.inviteeEmail().trim().toLowerCase(Locale.ROOT);
        CuratorInvitation saved = invitationRepository.save(new CuratorInvitation(
                UUID.randomUUID(),
                generateToken(),
                normalizedEmail,
                admin.id(),
                trimToNull(request.note()),
                Instant.now().plus(INVITATION_LIFETIME)
        ));

        auditTrailPort.record(
                admin.id(),
                "CURATOR_INVITATION_ISSUED",
                "curator_invitation",
                saved.getId().toString(),
                null,
                InvitationStatus.ISSUED.name(),
                "Invited " + normalizedEmail
        );
        return CuratorInvitationResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<CuratorInvitationResponse> listInvitations() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        List<CuratorInvitation> rows = user.hasRole("ADMIN")
                ? invitationRepository.findAllByInvitedByIdOrderByCreatedAtDesc(user.id())
                : invitationRepository.findAllByInviteeEmailIgnoreCaseOrderByCreatedAtDesc(user.email());
        return rows.stream().map(CuratorInvitationResponse::from).toList();
    }

    @Transactional
    public CuratorInvitationResponse acceptInvitation(String token) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        requireVerifiedActiveUser(user, "accepting a curator invitation");
        CuratorInvitation invitation = validateOrAcceptInvitation(token, user);
        return CuratorInvitationResponse.from(invitation);
    }

    private CuratorInvitation validateOrAcceptInvitation(String rawToken, AuthenticatedUserSummary user) {
        CuratorInvitation invitation = invitationRepository.findByToken(rawToken.trim())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "INVITATION_NOT_FOUND",
                        "Curator invitation token was not found."
                ));

        if (!invitation.getInviteeEmail().equalsIgnoreCase(user.email())) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "INVITATION_EMAIL_MISMATCH",
                    "This curator invitation was issued for a different email address."
            );
        }

        Instant now = Instant.now();
        if (invitation.getStatus() == InvitationStatus.REVOKED) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "INVITATION_REVOKED",
                    "This curator invitation has been revoked."
            );
        }
        if (invitation.getStatus() == InvitationStatus.ISSUED && invitation.isExpired(now)) {
            invitation.markExpired();
            invitationRepository.save(invitation);
            throw new DomainException(
                    HttpStatus.GONE,
                    "INVITATION_EXPIRED",
                    "This curator invitation has expired."
            );
        }
        if (invitation.getStatus() == InvitationStatus.EXPIRED) {
            throw new DomainException(
                    HttpStatus.GONE,
                    "INVITATION_EXPIRED",
                    "This curator invitation has expired."
            );
        }
        if (invitation.getStatus() == InvitationStatus.ACCEPTED) {
            if (!user.id().equals(invitation.getAcceptedById())) {
                throw new DomainException(
                        HttpStatus.CONFLICT,
                        "INVITATION_ALREADY_USED",
                        "This curator invitation has already been accepted."
                );
            }
            return invitation;
        }

        // Accepting an invitation links to the applicant's email and grants no CURATOR role.
        invitation.accept(user.id(), now);
        CuratorInvitation saved = invitationRepository.save(invitation);
        auditTrailPort.record(
                user.id(),
                "CURATOR_INVITATION_ACCEPTED",
                "curator_invitation",
                saved.getId().toString(),
                InvitationStatus.ISSUED.name(),
                InvitationStatus.ACCEPTED.name(),
                "Curator invitation linked to applicant account."
        );
        return saved;
    }

    private void requireVerifiedActiveUser(AuthenticatedUserSummary user, String action) {
        if (!user.isContactVerified()) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "CONTACT_VERIFICATION_REQUIRED",
                    "Verified email and phone number are required before " + action + "."
            );
        }
        if ("SUSPENDED".equalsIgnoreCase(user.accountStatus())
                || "DEACTIVATED".equalsIgnoreCase(user.accountStatus())) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_NOT_ACTIVE",
                    "Your account is not eligible for " + action + "."
            );
        }
    }

    private List<String> normalizePortfolioUrls(List<String> rawUrls) {
        if (rawUrls == null || rawUrls.isEmpty()) {
            return List.of();
        }
        List<String> cleaned = rawUrls.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        for (String url : cleaned) {
            if (url.startsWith("/")) {
                continue;
            }
            try {
                URI uri = URI.create(url);
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
                if ((!"http".equals(scheme) && !"https".equals(scheme)) || uri.getHost() == null) {
                    throw new DomainException(
                            HttpStatus.BAD_REQUEST,
                            "INVALID_PORTFOLIO_URL",
                            "Reference URLs must be valid http(s) links or uploaded asset paths."
                    );
                }
            } catch (IllegalArgumentException ex) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_PORTFOLIO_URL",
                        "Reference URLs must be valid http(s) links or uploaded asset paths."
                );
            }
        }
        return cleaned;
    }

    private String generateToken() {
        byte[] bytes = new byte[24];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String trimToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
