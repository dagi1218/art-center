package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.ReinstatementRequestDto;
import com.artcenter.identity.api.RoleActionRequest;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistReinstatementRequest;
import com.artcenter.identity.domain.RoleAuthorizationHistoryEntry;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.ArtistReinstatementRequestRepository;
import com.artcenter.identity.infrastructure.RoleAuthorizationHistoryRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArtistAuthorizationLifecycleServiceTest {

    @Mock
    private CurrentUserPort currentUserPort;
    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private UserRoleRepository userRoleRepository;
    @Mock
    private RoleAuthorizationHistoryRepository historyRepository;
    @Mock
    private ArtistReinstatementRequestRepository reinstatementRepository;
    @Mock
    private AuditTrailPort auditTrailPort;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private ArtistAuthorizationLifecycleService service;

    private final UUID adminId = UUID.randomUUID();
    private final UUID artistId = UUID.randomUUID();
    private AuthenticatedUserSummary adminUser;
    private AuthenticatedUserSummary artistUser;

    @BeforeEach
    void setUp() {
        service = new ArtistAuthorizationLifecycleService(
                currentUserPort,
                userAccountRepository,
                userRoleRepository,
                historyRepository,
                reinstatementRepository,
                auditTrailPort,
                eventPublisher
        );
        adminUser = new AuthenticatedUserSummary(
                adminId, "admin@artcenter.test", true, true, "ACTIVE", Set.of("ADMIN")
        );
        artistUser = new AuthenticatedUserSummary(
                artistId, "artist@artcenter.test", true, true, "ACTIVE", Set.of("BUYER")
        );
        lenient().when(userRoleRepository.save(any(UserRole.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(historyRepository.save(any(RoleAuthorizationHistoryEntry.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(reinstatementRepository.save(any(ArtistReinstatementRequest.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void suspendArtistRole_updatesRoleOnly_andPreservesGeneralAccountStatus() {
        when(currentUserPort.requireCurrentUser()).thenReturn(adminUser);
        UserAccount account = new UserAccount(artistId, "artist@artcenter.test", "+251911000001", "Test", "Artist", true, true, "ACTIVE");
        UserRole role = new UserRole(UUID.randomUUID(), artistId, "ARTIST", "ACTIVE");

        when(userAccountRepository.findById(artistId)).thenReturn(Optional.of(account));
        when(userRoleRepository.findByUserIdAndRoleType(artistId, "ARTIST")).thenReturn(Optional.of(role));

        var response = service.applyRoleAction(
                artistId,
                new RoleActionRequest("ARTIST", "SUSPEND", "Repeated policy violation pending review.")
        );

        assertEquals("SUSPENDED", role.getAuthorizationState());
        assertEquals("SUSPENDED", response.authorizationState());
        assertEquals("ACTIVE", account.getAccountStatus());
        verify(historyRepository).save(any(RoleAuthorizationHistoryEntry.class));
        verify(auditTrailPort).record(eq(adminId), eq("ROLE_AUTHORIZATION_SUSPEND"), eq("USER_ROLE"),
                eq(artistId + ":ARTIST"), eq("ACTIVE"), eq("SUSPENDED"), any());
        verify(eventPublisher).publishEvent(any(RoleAuthorizationChangedEvent.class));
    }

    @Test
    void revokeArtistRole_updatesRoleOnly_andPreservesGeneralAccountStatus() {
        when(currentUserPort.requireCurrentUser()).thenReturn(adminUser);
        UserAccount account = new UserAccount(artistId, "artist@artcenter.test", "+251911000001", "Test", "Artist", true, true, "ACTIVE");
        UserRole role = new UserRole(UUID.randomUUID(), artistId, "ARTIST", "ACTIVE");
        when(userAccountRepository.findById(artistId)).thenReturn(Optional.of(account));
        when(userRoleRepository.findByUserIdAndRoleType(artistId, "ARTIST")).thenReturn(Optional.of(role));

        var response = service.applyRoleAction(
                artistId,
                new RoleActionRequest("ARTIST", "REVOKE", "Permanent authorization revocation."));

        assertEquals("REVOKED", role.getAuthorizationState());
        assertEquals("ACTIVE", account.getAccountStatus());
        assertEquals("ACTIVE", response.accountStatus());
        verify(userRoleRepository).save(role);
        verify(auditTrailPort).record(eq(adminId), eq("ROLE_AUTHORIZATION_REVOKE"), eq("USER_ROLE"),
                eq(artistId + ":ARTIST"), eq("ACTIVE"), eq("REVOKED"), any());
    }

    @Test
    void revokeArtistRole_blocksSubsequentReinstatement() {
        when(currentUserPort.requireCurrentUser()).thenReturn(adminUser);
        UserAccount account = new UserAccount(artistId, "artist@artcenter.test", "+251911000001", "Test", "Artist", true, true, "ACTIVE");
        UserRole role = new UserRole(UUID.randomUUID(), artistId, "ARTIST", "REVOKED");

        when(userAccountRepository.findById(artistId)).thenReturn(Optional.of(account));
        when(userRoleRepository.findByUserIdAndRoleType(artistId, "ARTIST")).thenReturn(Optional.of(role));

        DomainException ex = assertThrows(DomainException.class, () -> service.applyRoleAction(
                artistId,
                new RoleActionRequest("ARTIST", "REINSTATE", "Attempting invalid reinstatement.")
        ));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("ROLE_PERMANENTLY_REVOKED", ex.getCode());
    }

    @Test
    void applyRoleAction_forbidsNonAdmin() {
        when(currentUserPort.requireCurrentUser()).thenReturn(artistUser);
        DomainException ex = assertThrows(DomainException.class, () -> service.applyRoleAction(
                artistId,
                new RoleActionRequest("ARTIST", "SUSPEND", "Unauthorized attempt.")
        ));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        verify(userRoleRepository, never()).save(any());
    }

    @Test
    void submitReinstatement_allowsSuspendedArtistOnly() {
        when(currentUserPort.requireCurrentUser()).thenReturn(artistUser);
        UserRole suspendedRole = new UserRole(UUID.randomUUID(), artistId, "ARTIST", "SUSPENDED");
        when(userRoleRepository.findByUserIdAndRoleType(artistId, "ARTIST")).thenReturn(Optional.of(suspendedRole));
        when(reinstatementRepository.existsByArtistIdAndStatus(artistId, ApplicationStatus.PENDING)).thenReturn(false);

        var response = service.submitReinstatement(new ReinstatementRequestDto(
                "I have corrected all provenance disclosures and updated my portfolio.",
                List.of("https://example.com/provenance.pdf")
        ));

        assertEquals("PENDING", response.status());
        assertEquals(artistId, response.artistId());
        verify(auditTrailPort).record(eq(artistId), eq("ARTIST_REINSTATEMENT_SUBMITTED"), any(), any(),
                eq("SUSPENDED"), eq("PENDING"), any());
        verify(eventPublisher).publishEvent(any(ArtistReinstatementSubmittedEvent.class));
    }

    @Test
    void submitReinstatement_rejectsRevokedArtist() {
        when(currentUserPort.requireCurrentUser()).thenReturn(artistUser);
        UserRole revokedRole = new UserRole(UUID.randomUUID(), artistId, "ARTIST", "REVOKED");
        when(userRoleRepository.findByUserIdAndRoleType(artistId, "ARTIST")).thenReturn(Optional.of(revokedRole));

        DomainException ex = assertThrows(DomainException.class, () -> service.submitReinstatement(
                new ReinstatementRequestDto("I would like to reapply for artist access after revocation.", List.of())
        ));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("ARTIST_AUTHORIZATION_REVOKED", ex.getCode());
    }

    @Test
    void decideReinstatement_approveRestoresArtistRole() {
        UUID reqId = UUID.randomUUID();
        when(currentUserPort.requireCurrentUser()).thenReturn(adminUser);
        ArtistReinstatementRequest req = new ArtistReinstatementRequest(
                reqId, artistId, "Corrected all required disclosures.", List.of());
        UserRole suspendedRole = new UserRole(UUID.randomUUID(), artistId, "ARTIST", "SUSPENDED");

        when(reinstatementRepository.findById(reqId)).thenReturn(Optional.of(req));
        when(userRoleRepository.findByUserIdAndRoleType(artistId, "ARTIST")).thenReturn(Optional.of(suspendedRole));

        var response = service.decideReinstatement(reqId, "APPROVE", "Compliance verified.");

        assertEquals("APPROVED", response.status());
        assertEquals("ACTIVE", suspendedRole.getAuthorizationState());
        verify(eventPublisher).publishEvent(any(ArtistReinstatementDecisionEvent.class));
    }

    @Test
    void decideReinstatement_rejectLeavesArtistSuspended() {
        UUID reqId = UUID.randomUUID();
        when(currentUserPort.requireCurrentUser()).thenReturn(adminUser);
        ArtistReinstatementRequest req = new ArtistReinstatementRequest(
                reqId, artistId, "Corrected disclosures.", List.of());
        UserRole suspendedRole = new UserRole(UUID.randomUUID(), artistId, "ARTIST", "SUSPENDED");

        when(reinstatementRepository.findById(reqId)).thenReturn(Optional.of(req));
        when(userRoleRepository.findByUserIdAndRoleType(artistId, "ARTIST")).thenReturn(Optional.of(suspendedRole));

        var response = service.decideReinstatement(reqId, "REJECT", "Insufficient provenance evidence provided.");

        assertEquals("REJECTED", response.status());
        assertEquals("SUSPENDED", suspendedRole.getAuthorizationState());
        ArgumentCaptor<RoleAuthorizationHistoryEntry> captor = ArgumentCaptor.forClass(RoleAuthorizationHistoryEntry.class);
        verify(historyRepository).save(captor.capture());
        assertEquals("REINSTATE_REJECTED", captor.getValue().getAction());
        assertEquals("SUSPENDED", captor.getValue().getNewState());
        verify(eventPublisher).publishEvent(any(ArtistReinstatementDecisionEvent.class));
    }

    @Test
    void nonAdminCannotDecideReinstatement() {
        UUID requestId = UUID.randomUUID();
        when(currentUserPort.requireCurrentUser()).thenReturn(artistUser);

        DomainException ex = assertThrows(DomainException.class,
                () -> service.decideReinstatement(requestId, "APPROVE", "Looks good."));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("ADMIN_REQUIRED", ex.getCode());
        verify(reinstatementRepository, never()).findById(requestId);
    }
}
