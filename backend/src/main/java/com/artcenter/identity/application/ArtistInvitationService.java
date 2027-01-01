package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.EmailDeliveryCategory;
import com.artcenter.common.ports.EmailSenderPort;
import com.artcenter.identity.api.ArtistInvitationRequest;
import com.artcenter.identity.api.ArtistInvitationResponse;
import com.artcenter.identity.domain.ArtistInvitation;
import com.artcenter.identity.domain.InvitationStatus;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.ArtistInvitationRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Manages artist onboarding invitations issued by administrators or curators (ART-26, FR-ART-001).
 */
@Service
public class ArtistInvitationService {

    private static final Logger log = LoggerFactory.getLogger(ArtistInvitationService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final long INVITATION_TTL_DAYS = 14;

    private final CurrentUserPort currentUserPort;
    private final ArtistInvitationRepository invitationRepository;
    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;
    private final AuditTrailPort auditTrailPort;
    private final EmailSenderPort emailSenderPort;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${artcenter.app.public-url:http://localhost:3000}")
    private String publicAppUrl;

    public ArtistInvitationService(
            CurrentUserPort currentUserPort,
            ArtistInvitationRepository invitationRepository,
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository,
            AuditTrailPort auditTrailPort,
            EmailSenderPort emailSenderPort,
            ApplicationEventPublisher eventPublisher
    ) {
        this.currentUserPort = currentUserPort;
        this.invitationRepository = invitationRepository;
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.auditTrailPort = auditTrailPort;
        this.emailSenderPort = emailSenderPort;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public ArtistInvitationResponse issueInvitation(ArtistInvitationRequest request) {
        AuthenticatedUserSummary issuer = currentUserPort.requireCurrentUser();
        if (!issuer.hasRole("ADMIN") && !issuer.hasRole("CURATOR")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "INSUFFICIENT_ROLE",
                    "Only administrators or authorized curators can issue artist invitations."
            );
        }
        if (!issuer.isContactVerified()) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "CONTACT_VERIFICATION_REQUIRED",
                    "Verified email and phone number are required before issuing invitations."
            );
        }

        String normalizedEmail = request.inviteeEmail().trim().toLowerCase(Locale.ROOT);
        rejectIfAlreadyAuthorizedArtist(normalizedEmail);

        Instant now = Instant.now();
        expireStaleInvitations(normalizedEmail, now);

        boolean activeInviteExists = invitationRepository
                .findAllByInviteeEmailIgnoreCaseOrderByCreatedAtDesc(normalizedEmail)
                .stream()
                .anyMatch(inv -> inv.getStatus() == InvitationStatus.ISSUED);
        if (activeInviteExists) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ACTIVE_INVITATION_EXISTS",
                    "An active invitation already exists for this email address."
            );
        }

        String note = trimToNull(request.note());
        ArtistInvitation saved = invitationRepository.save(new ArtistInvitation(
                UUID.randomUUID(),
                generateSecureToken(),
                normalizedEmail,
                issuer.id(),
                note,
                now.plus(INVITATION_TTL_DAYS, ChronoUnit.DAYS)
        ));

        auditTrailPort.record(
                issuer.id(),
                "ARTIST_INVITATION_ISSUED",
                "ARTIST_INVITATION",
                saved.getId().toString(),
                null,
                "ISSUED:" + normalizedEmail,
                note
        );

        dispatchInvitationEmail(saved);
        eventPublisher.publishEvent(new ArtistInvitationIssuedEvent(
                saved.getId(),
                issuer.id(),
                saved.getInviteeEmail(),
                saved.getExpiresAt()
        ));

        return ArtistInvitationResponse.from(saved);
    }

    @Transactional
    public ArtistInvitationResponse getInvitation(String token) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        ArtistInvitation invitation = requireInvitationByToken(token);

        boolean allowed = user.hasRole("ADMIN")
                || invitation.getInvitedById().equals(user.id())
                || user.email().equalsIgnoreCase(invitation.getInviteeEmail());
        if (!allowed) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "INVITATION_ACCESS_DENIED",
                    "You are not authorized to view this artist invitation."
            );
        }

        refreshExpiryIfNeeded(invitation, Instant.now());
        return ArtistInvitationResponse.from(invitation);
    }

    @Transactional
    public List<ArtistInvitationResponse> listInvitations() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        Instant now = Instant.now();
        List<ArtistInvitation> list = (user.hasRole("ADMIN") || user.hasRole("CURATOR"))
                ? invitationRepository.findAllByInvitedByIdOrderByCreatedAtDesc(user.id())
                : invitationRepository.findAllByInviteeEmailIgnoreCaseOrderByCreatedAtDesc(user.email());

        list.forEach(inv -> refreshExpiryIfNeeded(inv, now));
        return list.stream().map(ArtistInvitationResponse::from).toList();
    }

    @Transactional
    public ArtistInvitationResponse acceptInvitation(String token) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        if (!user.isContactVerified()) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "CONTACT_VERIFICATION_REQUIRED",
                    "Verified email and phone number are required before accepting an invitation."
            );
        }

        ArtistInvitation invitation = requireInvitationByToken(token);
        if (!user.email().equalsIgnoreCase(invitation.getInviteeEmail())) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "INVITATION_EMAIL_MISMATCH",
                    "This invitation was issued for a different email address."
            );
        }

        Instant now = Instant.now();
        if (invitation.getStatus() == InvitationStatus.EXPIRED
                || (invitation.getStatus() == InvitationStatus.ISSUED && invitation.isExpired(now))) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "INVITATION_EXPIRED",
                    "This artist invitation has expired."
            );
        }
        if (invitation.getStatus() != InvitationStatus.ISSUED) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "INVITATION_NOT_ACCEPTABLE",
                    "This artist invitation can no longer be accepted."
            );
        }

        // Accepting an invitation enables invited application entry without auto-granting ARTIST privileges.
        invitation.markAccepted(user.id(), now);
        ArtistInvitation saved = invitationRepository.save(invitation);

        auditTrailPort.record(
                user.id(),
                "ARTIST_INVITATION_ACCEPTED",
                "ARTIST_INVITATION",
                saved.getId().toString(),
                InvitationStatus.ISSUED.name(),
                InvitationStatus.ACCEPTED.name(),
                null
        );

        eventPublisher.publishEvent(new ArtistInvitationAcceptedEvent(
                saved.getId(),
                user.id(),
                saved.getInviteeEmail(),
                saved.getAcceptedAt()
        ));

        return ArtistInvitationResponse.from(saved);
    }

    @Transactional
    public void validateOrAcceptForApplication(String rawToken, AuthenticatedUserSummary applicant) {
        ArtistInvitation invitation = requireInvitationByToken(rawToken);
        if (!applicant.email().equalsIgnoreCase(invitation.getInviteeEmail())) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "INVITATION_EMAIL_MISMATCH",
                    "The supplied invitation token belongs to another email address."
            );
        }

        Instant now = Instant.now();
        if (invitation.getStatus() == InvitationStatus.EXPIRED
                || (invitation.getStatus() == InvitationStatus.ISSUED && invitation.isExpired(now))) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "INVITATION_EXPIRED",
                    "The supplied artist invitation has expired."
            );
        }

        if (invitation.getStatus() == InvitationStatus.ISSUED) {
            invitation.markAccepted(applicant.id(), now);
            invitationRepository.save(invitation);
            auditTrailPort.record(
                    applicant.id(),
                    "ARTIST_INVITATION_ACCEPTED",
                    "ARTIST_INVITATION",
                    invitation.getId().toString(),
                    InvitationStatus.ISSUED.name(),
                    InvitationStatus.ACCEPTED.name(),
                    "Accepted during artist application submission"
            );
            return;
        }

        if (invitation.getStatus() != InvitationStatus.ACCEPTED
                || !applicant.id().equals(invitation.getAcceptedById())) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "INVITATION_NOT_ACCEPTABLE",
                    "The supplied artist invitation is not valid for this application."
            );
        }
    }

    private ArtistInvitation requireInvitationByToken(String token) {
        String normalized = trimToNull(token);
        if (normalized == null) {
            throw new DomainException(
                    HttpStatus.NOT_FOUND,
                    "INVITATION_NOT_FOUND",
                    "Artist invitation was not found."
            );
        }
        return invitationRepository.findByToken(normalized)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "INVITATION_NOT_FOUND",
                        "Artist invitation was not found."
                ));
    }

    private void rejectIfAlreadyAuthorizedArtist(String normalizedEmail) {
        UserAccount existing = userAccountRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);
        if (existing == null) {
            return;
        }
        boolean isArtist = userRoleRepository
                .findAllByUserIdAndAuthorizationState(existing.getId(), "ACTIVE")
                .stream()
                .map(UserRole::getRoleType)
                .anyMatch("ARTIST"::equals);
        if (isArtist) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ALREADY_AUTHORIZED_ARTIST",
                    "That email already belongs to an authorized artist account."
            );
        }
    }

    private void expireStaleInvitations(String email, Instant now) {
        List<ArtistInvitation> list = invitationRepository
                .findAllByInviteeEmailIgnoreCaseOrderByCreatedAtDesc(email);
        for (ArtistInvitation inv : list) {
            refreshExpiryIfNeeded(inv, now);
        }
    }

    private void refreshExpiryIfNeeded(ArtistInvitation invitation, Instant now) {
        if (invitation.getStatus() == InvitationStatus.ISSUED && invitation.isExpired(now)) {
            invitation.markExpired();
            invitationRepository.save(invitation);
        }
    }

    private void dispatchInvitationEmail(ArtistInvitation invitation) {
        String baseUrl = publicAppUrl.endsWith("/")
                ? publicAppUrl.substring(0, publicAppUrl.length() - 1)
                : publicAppUrl;
        String link = baseUrl + "/apply?invitation=" + invitation.getToken();
        String noteSection = invitation.getNote() == null ? "" : "\n\nCurator/Admin note:\n" + invitation.getNote();
        String body = "You have been invited to apply for Artist authorization on ArtCenter.\n\n"
                + "Sign in with this email address and open:\n" + link
                + "\n\nThis invitation expires on " + invitation.getExpiresAt() + "."
                + noteSection;
        try {
            emailSenderPort.send(
                    invitation.getInviteeEmail(),
                    "You are invited to apply as an Artist on ArtCenter",
                    body,
                    EmailDeliveryCategory.ONBOARDING
            );
        } catch (RuntimeException ex) {
            log.error(
                    "Artist invitation email delivery failed: invitationId={}, exceptionType={}",
                    invitation.getId(),
                    ex.getClass().getSimpleName()
            );
        }
    }

    private String generateSecureToken() {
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
