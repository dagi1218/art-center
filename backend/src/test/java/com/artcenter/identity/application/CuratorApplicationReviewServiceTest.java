package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.CuratorApplication;
import com.artcenter.identity.domain.CuratorApplicationHistoryEntry;
import com.artcenter.identity.domain.CuratorProfile;
import com.artcenter.identity.api.ProfessionalCredentialBadgeResponse;
import com.artcenter.identity.infrastructure.CuratorApplicationHistoryRepository;
import com.artcenter.identity.infrastructure.CuratorApplicationRepository;
import com.artcenter.identity.infrastructure.CuratorProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CuratorApplicationReviewServiceTest {

    @Mock
    private CurrentUserPort currentUserPort;
    @Mock
    private CuratorApplicationRepository applicationRepository;
    @Mock
    private CuratorApplicationHistoryRepository historyRepository;
    @Mock
    private CuratorProfileRepository curatorProfileRepository;
    @Mock
    private RoleAssignmentService roleAssignmentService;
    @Mock
    private AuditTrailPort auditTrailPort;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private ProfessionalCredentialBadgeService credentialBadgeService;

    private CuratorApplicationReviewService service;

    private final UUID adminId = UUID.randomUUID();
    private final UUID applicantId = UUID.randomUUID();
    private final UUID applicationId = UUID.randomUUID();
    private AuthenticatedUserSummary adminUser;
    private AuthenticatedUserSummary regularUser;

    @BeforeEach
    void setUp() {
        service = new CuratorApplicationReviewService(
                currentUserPort,
                applicationRepository,
                historyRepository,
                curatorProfileRepository,
                roleAssignmentService,
                auditTrailPort,
                eventPublisher,
                credentialBadgeService
        );
        adminUser = new AuthenticatedUserSummary(
                adminId, "admin@artcenter.test", true, true, "ACTIVE", Set.of("ADMIN")
        );
        regularUser = new AuthenticatedUserSummary(
                applicantId, "user@artcenter.test", true, true, "ACTIVE", Set.of("BUYER")
        );
        lenient().when(applicationRepository.save(any(CuratorApplication.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(historyRepository.save(any(CuratorApplicationHistoryEntry.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(curatorProfileRepository.save(any(CuratorProfile.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void approve_grantsCuratorRoleAndCreatesProfile() {
        when(currentUserPort.requireCurrentUser()).thenReturn(adminUser);
        CuratorApplication app = new CuratorApplication(
                applicationId, applicantId, "Independent curator of contemporary Ethiopian art.",
                "Addis Art Space", List.of("https://example.com/exhibition"), null
        );
        when(applicationRepository.findById(applicationId)).thenReturn(Optional.of(app));
        when(curatorProfileRepository.findById(applicantId)).thenReturn(Optional.empty());

        var response = service.decide(applicationId, "APPROVE", "Strong curatorial history.");

        assertEquals("APPROVED", response.status());
        verify(roleAssignmentService).assignRole(
                eq(applicantId), eq("CURATOR"), eq("ACTIVE"), eq(adminId), eq("Strong curatorial history."));
        verify(curatorProfileRepository).save(any(CuratorProfile.class));
        verify(historyRepository).save(any(CuratorApplicationHistoryEntry.class));
        verify(auditTrailPort).record(eq(adminId), eq("CURATOR_APPLICATION_APPROVED"),
                eq("curator_application"), eq(applicationId.toString()), eq("PENDING"), eq("APPROVED"), any());
        verify(eventPublisher).publishEvent(any(CuratorApplicationDecisionEvent.class));
    }

    @Test
    void reject_grantsNoRoleAndCreatesNoProfile() {
        when(currentUserPort.requireCurrentUser()).thenReturn(adminUser);
        CuratorApplication app = new CuratorApplication(
                applicationId, applicantId, "Bio text", null, List.of(), null
        );
        when(applicationRepository.findById(applicationId)).thenReturn(Optional.of(app));

        var response = service.decide(applicationId, "REJECT", "Insufficient exhibition references.");

        assertEquals("REJECTED", response.status());
        verify(roleAssignmentService, never()).assignRole(any(), any(), any(), any(), any());
        verify(curatorProfileRepository, never()).save(any());
        verify(auditTrailPort).record(eq(adminId), eq("CURATOR_APPLICATION_REJECTED"),
                eq("curator_application"), eq(applicationId.toString()), eq("PENDING"), eq("REJECTED"), any());
        verify(eventPublisher).publishEvent(any(CuratorApplicationDecisionEvent.class));
    }

    @Test
    void reject_requiresReason() {
        when(currentUserPort.requireCurrentUser()).thenReturn(adminUser);
        CuratorApplication app = new CuratorApplication(
                applicationId, applicantId, "Bio text", null, List.of(), null
        );
        when(applicationRepository.findById(applicationId)).thenReturn(Optional.of(app));

        DomainException ex = assertThrows(DomainException.class,
                () -> service.decide(applicationId, "REJECT", "No"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("REJECTION_REASON_REQUIRED", ex.getCode());
    }

    @Test
    void decide_forbidsNonAdmin() {
        when(currentUserPort.requireCurrentUser()).thenReturn(regularUser);

        DomainException ex = assertThrows(DomainException.class,
                () -> service.decide(applicationId, "APPROVE", "Attempt"));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        verify(applicationRepository, never()).findById(any());
    }

    @Test
    void publicProfileUsesCurrentCredentialBadgeState() {
        when(credentialBadgeService.forUser(applicantId)).thenReturn(List.of(new ProfessionalCredentialBadgeResponse(
                "CURATOR", "Authorized Curator", "APPROVED", ProfessionalCredentialBadgeResponse.SCOPE)));
        when(curatorProfileRepository.findById(applicantId)).thenReturn(Optional.of(new CuratorProfile(
                applicantId, "Curatorial bio", "Gallery", List.of(), adminId)));

        var response = service.getPublicProfile(applicantId);

        assertEquals(1, response.badges().size());
        assertEquals("CURATOR", response.badges().get(0).category());
    }

    @Test
    void publicProfileIsHiddenWhenCurrentCredentialIsInvalid() {
        when(credentialBadgeService.forUser(applicantId)).thenReturn(List.of());

        DomainException ex = assertThrows(DomainException.class, () -> service.getPublicProfile(applicantId));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        verify(curatorProfileRepository, never()).findById(applicantId);
    }
}
