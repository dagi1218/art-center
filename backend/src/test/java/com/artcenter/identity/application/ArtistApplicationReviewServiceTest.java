package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.ArtistApplicationResponse;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistApplication;
import com.artcenter.identity.domain.ArtistApplicationHistoryEntry;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.ArtistApplicationHistoryRepository;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ArtistApplicationReviewServiceTest {

    private final CurrentUserPort currentUserPort = mock(CurrentUserPort.class);
    private final ArtistApplicationRepository applicationRepository = mock(ArtistApplicationRepository.class);
    private final ArtistApplicationHistoryRepository historyRepository = mock(ArtistApplicationHistoryRepository.class);
    private final UserRoleRepository userRoleRepository = mock(UserRoleRepository.class);
    private final AuditTrailPort auditTrailPort = mock(AuditTrailPort.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);

    private final ArtistApplicationReviewService service = new ArtistApplicationReviewService(
            currentUserPort,
            applicationRepository,
            historyRepository,
            userRoleRepository,
            auditTrailPort,
            eventPublisher
    );

    @Test
    void approveGrantsArtistRoleRecordsHistoryAuditAndEmitsEvent() {
        UUID adminId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        ArtistApplication app = pendingApplication(applicantId);

        when(currentUserPort.requireCurrentUser()).thenReturn(adminUser(adminId));
        when(applicationRepository.findById(app.getId())).thenReturn(Optional.of(app));
        when(applicationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(userRoleRepository.findByUserIdAndRoleType(applicantId, "ARTIST")).thenReturn(Optional.empty());

        ArtistApplicationResponse response = service.decide(app.getId(), "APPROVE", "Strong portfolio.");

        assertThat(response.status()).isEqualTo("APPROVED");
        assertThat(response.reviewerNote()).isEqualTo("Strong portfolio.");
        verify(userRoleRepository).save(any(UserRole.class));
        verify(historyRepository).save(any(ArtistApplicationHistoryEntry.class));
        verify(auditTrailPort).record(
                eq(adminId),
                eq("ARTIST_APPLICATION_APPROVED"),
                eq("artist_application"),
                eq(app.getId().toString()),
                eq("PENDING"),
                eq("APPROVED"),
                eq("Strong portfolio.")
        );
        ArgumentCaptor<ArtistApplicationDecisionEvent> eventCaptor =
                ArgumentCaptor.forClass(ArtistApplicationDecisionEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().decision()).isEqualTo(ApplicationStatus.APPROVED);
        assertThat(eventCaptor.getValue().applicantId()).isEqualTo(applicantId);
    }

    @Test
    void rejectRequiresReasonAndLeavesApplicantWithoutArtistRole() {
        UUID adminId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        ArtistApplication app = pendingApplication(applicantId);

        when(currentUserPort.requireCurrentUser()).thenReturn(adminUser(adminId));
        when(applicationRepository.findById(app.getId())).thenReturn(Optional.of(app));
        when(applicationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> service.decide(app.getId(), "REJECT", "no"))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("REJECTION_REASON_REQUIRED"));

        ArtistApplicationResponse rejected = service.decide(app.getId(), "REJECT", "Portfolio links are inaccessible.");
        assertThat(rejected.status()).isEqualTo("REJECTED");
        assertThat(rejected.reviewerNote()).isEqualTo("Portfolio links are inaccessible.");
        verify(userRoleRepository, never()).save(any(UserRole.class));
        verify(historyRepository).save(any(ArtistApplicationHistoryEntry.class));
        verify(eventPublisher).publishEvent(any(ArtistApplicationDecisionEvent.class));
    }

    @Test
    void nonAdminCannotDecideApplication() {
        UUID userId = UUID.randomUUID();
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                userId, "buyer@example.com", true, true, "ACTIVE", Set.of("BUYER")
        ));

        assertThatThrownBy(() -> service.decide(UUID.randomUUID(), "APPROVE", "ok"))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void rejectsDecisionOnNonPendingApplication() {
        UUID adminId = UUID.randomUUID();
        ArtistApplication app = pendingApplication(UUID.randomUUID());
        app.approve(adminId, "Done");

        when(currentUserPort.requireCurrentUser()).thenReturn(adminUser(adminId));
        when(applicationRepository.findById(app.getId())).thenReturn(Optional.of(app));

        assertThatThrownBy(() -> service.decide(app.getId(), "REJECT", "Too late now"))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    private AuthenticatedUserSummary adminUser(UUID id) {
        return new AuthenticatedUserSummary(
                id, "admin@example.com", true, true, "ACTIVE", Set.of("ADMIN")
        );
    }

    private ArtistApplication pendingApplication(UUID applicantId) {
        return new ArtistApplication(
                UUID.randomUUID(),
                applicantId,
                "Selam Tesfaye",
                "Addis Ababa",
                "Oil painting",
                "https://selam.art",
                List.of("https://selam.art/work-1"),
                "Contemporary Ethiopian painter working with layered earth pigments and canvas.",
                true,
                null
        );
    }
}
