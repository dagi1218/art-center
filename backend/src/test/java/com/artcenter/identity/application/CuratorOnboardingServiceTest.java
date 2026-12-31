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
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CuratorOnboardingServiceTest {

    private final CurrentUserPort currentUserPort = mock(CurrentUserPort.class);
    private final CuratorApplicationRepository applicationRepository = mock(CuratorApplicationRepository.class);
    private final CuratorInvitationRepository invitationRepository = mock(CuratorInvitationRepository.class);
    private final AuditTrailPort auditTrailPort = mock(AuditTrailPort.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);

    private final CuratorOnboardingService service = new CuratorOnboardingService(
            currentUserPort,
            applicationRepository,
            invitationRepository,
            auditTrailPort,
            eventPublisher
    );

    @Test
    void directApplicationIsPendingAndDoesNotRequireOrConsumeAnInvitation() {
        UUID userId = UUID.randomUUID();
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                userId, "direct@example.com", true, true, "ACTIVE", Set.of("BUYER")
        ));
        when(applicationRepository.existsByApplicantIdAndStatus(userId, ApplicationStatus.PENDING)).thenReturn(false);
        when(applicationRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        CuratorApplicationResponse response = service.submitApplication(new CuratorApplicationRequest(
                "Independent curator documenting contemporary Ethiopian photography and archives.",
                "Addis Archive", List.of("https://archive.example.com/exhibitions"), null
        ));

        assertThat(response.status()).isEqualTo("PENDING");
        assertThat(response.invitationToken()).isNull();
        verify(invitationRepository, org.mockito.Mockito.never()).findByToken(any());
        verify(auditTrailPort).record(eq(userId), eq("CURATOR_APPLICATION_SUBMITTED"),
                eq("curator_application"), eq(response.id().toString()), eq(null), eq("PENDING"),
                eq("Direct curator application."));
    }

    @Test
    void submitsPendingCuratorApplicationWithLinkedInvitationAndEmitsEvent() {
        UUID userId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        CuratorInvitation inv = new CuratorInvitation(
                UUID.randomUUID(), "cur-token-123", "curator@example.com", adminId,
                "Welcome", Instant.now().plus(7, ChronoUnit.DAYS)
        );
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                userId, "curator@example.com", true, true, "ACTIVE", Set.of("BUYER")
        ));
        when(applicationRepository.existsByApplicantIdAndStatus(userId, ApplicationStatus.PENDING))
                .thenReturn(false);
        when(invitationRepository.findByToken("cur-token-123")).thenReturn(Optional.of(inv));
        when(invitationRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(applicationRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        CuratorApplicationResponse response = service.submitApplication(new CuratorApplicationRequest(
                "Ten years curating contemporary East African painting and sculpture exhibitions.",
                "Addis Ababa Museum",
                List.of("https://museum.example.com/2026"),
                "cur-token-123"
        ));

        assertThat(response.status()).isEqualTo("PENDING");
        assertThat(response.invitationToken()).isEqualTo("cur-token-123");
        assertThat(inv.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);
        verify(auditTrailPort).record(
                eq(userId),
                eq("CURATOR_APPLICATION_SUBMITTED"),
                eq("curator_application"),
                eq(response.id().toString()),
                eq(null),
                eq("PENDING"),
                any()
        );
        verify(eventPublisher).publishEvent(any(CuratorApplicationSubmittedEvent.class));
    }

    @Test
    void rejectsNonAdminInvitationIssuanceAndDuplicatePendingApplication() {
        UUID buyerId = UUID.randomUUID();
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                buyerId, "buyer@example.com", true, true, "ACTIVE", Set.of("BUYER")
        ));

        assertThatThrownBy(() -> service.issueInvitation(new CuratorInvitationRequest("next@example.com", "hi")))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        when(applicationRepository.existsByApplicantIdAndStatus(buyerId, ApplicationStatus.PENDING))
                .thenReturn(true);
        assertThatThrownBy(() -> service.submitApplication(new CuratorApplicationRequest(
                "Experienced curator focusing on archival Ethiopian photography collections.",
                null, List.of(), null
        )))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void adminCanIssueCuratorInvitationAndRejectsEmailMismatchOnAccept() {
        UUID adminId = UUID.randomUUID();
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                adminId, "admin@example.com", true, true, "ACTIVE", Set.of("ADMIN")
        ));
        when(invitationRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        CuratorInvitationResponse issued = service.issueInvitation(
                new CuratorInvitationRequest("Invited@Example.com", "Exhibition lead")
        );
        assertThat(issued.inviteeEmail()).isEqualTo("invited@example.com");
        assertThat(issued.status()).isEqualTo("ISSUED");

        CuratorInvitation entity = new CuratorInvitation(
                issued.id(), issued.token(), "invited@example.com", adminId, "Note",
                Instant.now().plus(5, ChronoUnit.DAYS)
        );
        when(invitationRepository.findByToken(issued.token())).thenReturn(Optional.of(entity));
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                UUID.randomUUID(), "other@example.com", true, true, "ACTIVE", Set.of("BUYER")
        ));

        assertThatThrownBy(() -> service.acceptInvitation(issued.token()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("INVITATION_EMAIL_MISMATCH"));
    }

    @Test
    void matchingInviteeCanAcceptInvitationWithoutReceivingCuratorAuthorization() {
        UUID adminId = UUID.randomUUID();
        UUID inviteeId = UUID.randomUUID();
        CuratorInvitation invitation = new CuratorInvitation(
                UUID.randomUUID(), "matching-token", "match@example.com", adminId,
                "Exhibition lead", Instant.now().plus(5, ChronoUnit.DAYS)
        );
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                inviteeId, "match@example.com", true, true, "ACTIVE", Set.of("BUYER")
        ));
        when(invitationRepository.findByToken("matching-token")).thenReturn(Optional.of(invitation));
        when(invitationRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        CuratorInvitationResponse response = service.acceptInvitation("matching-token");

        assertThat(response.status()).isEqualTo("ACCEPTED");
        assertThat(invitation.getAcceptedById()).isEqualTo(inviteeId);
        verify(auditTrailPort).record(eq(inviteeId), eq("CURATOR_INVITATION_ACCEPTED"),
                eq("curator_invitation"), eq(invitation.getId().toString()), eq("ISSUED"), eq("ACCEPTED"), any());
    }
}
