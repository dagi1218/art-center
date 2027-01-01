package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.InstitutionVerificationRequest;
import com.artcenter.identity.domain.Institution;
import com.artcenter.identity.domain.InstitutionRepresentative;
import com.artcenter.identity.domain.InstitutionType;
import com.artcenter.identity.domain.InstitutionVerificationHistoryEntry;
import com.artcenter.identity.domain.RepresentativeScope;
import com.artcenter.identity.domain.VerificationStatus;
import com.artcenter.identity.infrastructure.InstitutionRepository;
import com.artcenter.identity.infrastructure.InstitutionRepresentativeRepository;
import com.artcenter.identity.infrastructure.InstitutionVerificationHistoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InstitutionVerificationServiceTest {

    @Mock
    private CurrentUserPort currentUserPort;
    @Mock
    private InstitutionRepository institutionRepository;
    @Mock
    private InstitutionRepresentativeRepository representativeRepository;
    @Mock
    private InstitutionVerificationHistoryRepository historyRepository;
    @Mock
    private AuditTrailPort auditTrailPort;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private InstitutionVerificationService service;

    private final UUID adminId = UUID.randomUUID();
    private final UUID repId = UUID.randomUUID();
    private final UUID instId = UUID.randomUUID();
    private AuthenticatedUserSummary adminUser;
    private AuthenticatedUserSummary repUser;

    @BeforeEach
    void setUp() {
        service = new InstitutionVerificationService(
                currentUserPort,
                institutionRepository,
                representativeRepository,
                historyRepository,
                auditTrailPort,
                eventPublisher
        );
        adminUser = new AuthenticatedUserSummary(
                adminId, "admin@artcenter.test", true, true, "ACTIVE", Set.of("ADMIN")
        );
        repUser = new AuthenticatedUserSummary(
                repId, "rep@gallery.test", true, true, "ACTIVE", Set.of("BUYER", "INSTITUTION_REP")
        );
        lenient().when(institutionRepository.save(any(Institution.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(historyRepository.save(any(InstitutionVerificationHistoryEntry.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void submitVerification_movesUnverifiedToPending() {
        when(currentUserPort.requireCurrentUser()).thenReturn(repUser);
        Institution inst = new Institution(
                instId, "Addis Gallery", InstitutionType.GALLERY, "Addis Ababa", "Desc", "https://gallery.test", repId);
        InstitutionRepresentative rep = new InstitutionRepresentative(
                UUID.randomUUID(), instId, repId, RepresentativeScope.MANAGER, repId);

        when(institutionRepository.findById(instId)).thenReturn(Optional.of(inst));
        when(representativeRepository.findByInstitutionIdAndUserIdAndStatus(instId, repId, "ACTIVE"))
                .thenReturn(Optional.of(rep));

        var response = service.submitVerification(
                instId,
                new InstitutionVerificationRequest(List.of("https://gallery.test/license.pdf"), "Business license attached.")
        );

        assertEquals("PENDING", response.verificationStatus());
        assertEquals(List.of("https://gallery.test/license.pdf"), response.supportingDocuments());
        verify(historyRepository).save(any(InstitutionVerificationHistoryEntry.class));
        verify(auditTrailPort).record(eq(repId), eq("INSTITUTION_VERIFICATION_SUBMITTED"),
                eq("institution"), eq(instId.toString()), eq("UNVERIFIED"), eq("PENDING"), any());
    }

    @Test
    void approve_marksInstitutionVerifiedAndNotifiesRepresentatives() {
        when(currentUserPort.requireCurrentUser()).thenReturn(adminUser);
        Institution inst = new Institution(
                instId, "Addis Gallery", InstitutionType.GALLERY, "Addis Ababa", "Desc", "https://gallery.test", repId);
        inst.submitVerification(List.of("https://gallery.test/license.pdf"), "Docs");
        UUID delegateId = UUID.randomUUID();
        InstitutionRepresentative rep = new InstitutionRepresentative(
                UUID.randomUUID(), instId, delegateId, RepresentativeScope.MANAGER, repId);

        when(institutionRepository.findById(instId)).thenReturn(Optional.of(inst));
        when(representativeRepository.findAllByInstitutionIdAndStatus(instId, "ACTIVE"))
                .thenReturn(List.of(rep));

        var response = service.decide(instId, "APPROVE", "License verified.");

        assertEquals("VERIFIED", response.verificationStatus());
        assertTrue(inst.isVerified());
        verify(historyRepository).save(any(InstitutionVerificationHistoryEntry.class));
        verify(auditTrailPort).record(eq(adminId), eq("INSTITUTION_VERIFICATION_APPROVED"),
                eq("institution"), eq(instId.toString()), eq("PENDING"), eq("VERIFIED"), any());
        ArgumentCaptor<InstitutionVerificationDecisionEvent> captor =
                ArgumentCaptor.forClass(InstitutionVerificationDecisionEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertTrue(captor.getValue().recipientIds().contains(repId));
        assertTrue(captor.getValue().recipientIds().contains(delegateId));
    }

    @Test
    void reject_returnsInstitutionToUnverifiedWithNoVerifiedPrivileges() {
        when(currentUserPort.requireCurrentUser()).thenReturn(adminUser);
        Institution inst = new Institution(
                instId, "Addis Gallery", InstitutionType.GALLERY, "Addis Ababa", "Desc", null, repId);
        inst.submitVerification(List.of("https://gallery.test/license.pdf"), "Docs");

        when(institutionRepository.findById(instId)).thenReturn(Optional.of(inst));
        when(representativeRepository.findAllByInstitutionIdAndStatus(instId, "ACTIVE"))
                .thenReturn(List.of());

        var response = service.decide(instId, "REJECT", "Document is expired.");

        assertEquals("UNVERIFIED", response.verificationStatus());
        assertFalse(inst.isVerified());
        assertEquals(VerificationStatus.UNVERIFIED, inst.getVerificationStatus());
        verify(historyRepository).save(any(InstitutionVerificationHistoryEntry.class));
        verify(auditTrailPort).record(eq(adminId), eq("INSTITUTION_VERIFICATION_REJECTED"),
                eq("institution"), eq(instId.toString()), eq("PENDING"), eq("UNVERIFIED"), any());
        verify(eventPublisher).publishEvent(any(InstitutionVerificationDecisionEvent.class));
    }

    @Test
    void decide_forbidsNonAdmin() {
        when(currentUserPort.requireCurrentUser()).thenReturn(repUser);

        DomainException ex = assertThrows(DomainException.class,
                () -> service.decide(instId, "APPROVE", "Self approve"));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        verify(institutionRepository, never()).save(any());
    }

    @Test
    void submitVerificationRejectsStaleMembershipWhenGlobalRepresentativeRoleIsSuspended() {
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                repId, "rep@gallery.test", true, true, "ACTIVE", Set.of("BUYER")));
        Institution inst = new Institution(
                instId, "Addis Gallery", InstitutionType.GALLERY, "Addis Ababa", "Desc", "https://gallery.test", repId);
        when(institutionRepository.findById(instId)).thenReturn(Optional.of(inst));
        DomainException ex = assertThrows(DomainException.class, () -> service.submitVerification(instId,
                new InstitutionVerificationRequest(List.of("https://gallery.test/license.pdf"), "Documents.")));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("INSTITUTION_FORBIDDEN", ex.getCode());
        verify(institutionRepository, never()).save(any());
    }
}
