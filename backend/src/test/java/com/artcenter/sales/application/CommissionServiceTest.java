
package com.artcenter.sales.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistProfile;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.communication.application.PlatformNotificationEvent;
import com.artcenter.sales.infrastructure.CommissionHistoryRepository;
import org.springframework.context.ApplicationEventPublisher;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import com.artcenter.sales.api.CommissionResponse;
import com.artcenter.sales.api.CreateCommissionRequest;
import com.artcenter.sales.api.UpdateCommissionRequest;
import com.artcenter.sales.domain.CommissionRequest;
import com.artcenter.sales.domain.CommissionStatus;
import com.artcenter.sales.infrastructure.CommissionRequestRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommissionServiceTest {

    @Mock
    private CommissionRequestRepository commissionRepository;

    @Mock
    private CommissionHistoryRepository historyRepository;

    @Mock
    private AuditTrailPort auditTrailPort;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private CurrentUserPort currentUserPort;

    @Mock
    private ArtistApplicationRepository applicationRepository;

    @Mock
    private UserRoleRepository userRoleRepository;

    @Mock
    private ArtistProfileRepository artistProfileRepository;

    @InjectMocks
    private CommissionService commissionService;

    private UUID buyerId;
    private UUID artistId;
    private CreateCommissionRequest request;
    private AuthenticatedUserSummary buyer;
    private UserRole artistRole;
    private ArtistProfile artistProfile;

    @BeforeEach
    void setUp() {
        buyerId = UUID.randomUUID();
        artistId = UUID.randomUUID();

        buyer = mock(AuthenticatedUserSummary.class);

        request = new CreateCommissionRequest(
                artistId,
                "I would like a custom portrait of my family.",
                new BigDecimal("5000.00"),
                LocalDate.now().plusDays(30)
        );

        artistRole = new UserRole(
                UUID.randomUUID(), artistId, "ARTIST", "ACTIVE"
        );

        artistProfile = mock(ArtistProfile.class);
    }

    private void givenEligibleArtist() {
        when(currentUserPort.requireCurrentUser()).thenReturn(buyer);
        when(buyer.id()).thenReturn(buyerId);

        when(applicationRepository.findByApplicantIdAndStatus(
                artistId, ApplicationStatus.APPROVED
        )).thenReturn(Optional.of(mock(
                com.artcenter.identity.domain.ArtistApplication.class
        )));

        when(userRoleRepository.findByUserIdAndRoleType(
                artistId, "ARTIST"
        )).thenReturn(Optional.of(artistRole));

        when(artistProfileRepository.findById(artistId))
                .thenReturn(Optional.of(artistProfile));

        when(artistProfile.isOpenForCommissions()).thenReturn(true);

        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createCommission_shouldCreateRequestSuccessfully() {
        givenEligibleArtist();

        CommissionResponse response =
                commissionService.createCommission(request);

        assertThat(response).isNotNull();
        assertThat(response.buyerId()).isEqualTo(buyerId);
        assertThat(response.artistId()).isEqualTo(artistId);
        assertThat(response.status()).isEqualTo(CommissionStatus.REQUESTED);
        assertThat(response.budgetEtb())
                .isEqualByComparingTo("5000.00");

        verify(commissionRepository).save(any(CommissionRequest.class));
    }

    @Test
    void createCommission_shouldRejectSelfRequest() {
        when(currentUserPort.requireCurrentUser()).thenReturn(buyer);
        when(buyer.id()).thenReturn(artistId);

        assertThatThrownBy(
                () -> commissionService.createCommission(request)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("yourself");

        verifyNoInteractions(applicationRepository);
        verify(commissionRepository, never()).save(any());
    }

    @Test
    void createCommission_shouldRejectUnapprovedArtist() {
        when(currentUserPort.requireCurrentUser()).thenReturn(buyer);
        when(buyer.id()).thenReturn(buyerId);

        when(applicationRepository.findByApplicantIdAndStatus(
                artistId, ApplicationStatus.APPROVED
        )).thenReturn(Optional.empty());

        assertThatThrownBy(
                () -> commissionService.createCommission(request)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("approved artist");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void createCommission_shouldRejectInactiveArtistRole() {
        when(currentUserPort.requireCurrentUser()).thenReturn(buyer);
        when(buyer.id()).thenReturn(buyerId);

        when(applicationRepository.findByApplicantIdAndStatus(
                artistId, ApplicationStatus.APPROVED
        )).thenReturn(Optional.of(mock(
                com.artcenter.identity.domain.ArtistApplication.class
        )));

        when(userRoleRepository.findByUserIdAndRoleType(
                artistId, "ARTIST"
        )).thenReturn(Optional.of(
                new UserRole(UUID.randomUUID(), artistId, "ARTIST", "SUSPENDED")
        ));

        assertThatThrownBy(
                () -> commissionService.createCommission(request)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("active artist role");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void createCommission_shouldRejectArtistNotAcceptingCommissions() {
        when(currentUserPort.requireCurrentUser()).thenReturn(buyer);
        when(buyer.id()).thenReturn(buyerId);

        when(applicationRepository.findByApplicantIdAndStatus(
                artistId, ApplicationStatus.APPROVED
        )).thenReturn(Optional.of(mock(
                com.artcenter.identity.domain.ArtistApplication.class
        )));

        when(userRoleRepository.findByUserIdAndRoleType(
                artistId, "ARTIST"
        )).thenReturn(Optional.of(artistRole));

        when(artistProfileRepository.findById(artistId))
                .thenReturn(Optional.of(artistProfile));

        when(artistProfile.isOpenForCommissions()).thenReturn(false);

        assertThatThrownBy(
                () -> commissionService.createCommission(request)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("not currently accepting");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void createCommission_shouldRejectMissingArtistProfile() {
        when(currentUserPort.requireCurrentUser()).thenReturn(buyer);
        when(buyer.id()).thenReturn(buyerId);

        when(applicationRepository.findByApplicantIdAndStatus(
                artistId, ApplicationStatus.APPROVED
        )).thenReturn(Optional.of(mock(
                com.artcenter.identity.domain.ArtistApplication.class
        )));

        when(userRoleRepository.findByUserIdAndRoleType(
                artistId, "ARTIST"
        )).thenReturn(Optional.of(artistRole));

        when(artistProfileRepository.findById(artistId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(
                () -> commissionService.createCommission(request)
        ).isInstanceOf(DomainException.class);

        verify(commissionRepository, never()).save(any());
    }

    // FR-COM-004 workflow test helpers

    private CommissionRequest createTestCommission() {
        return CommissionRequest.create(
                UUID.randomUUID(),
                buyerId,
                artistId,
                "Custom portrait",
                new BigDecimal("5000.00"),
                LocalDate.now().plusDays(30)
        );
    }

    private void givenCurrentUser(UUID userId) {
        AuthenticatedUserSummary user = mock(AuthenticatedUserSummary.class);
        when(currentUserPort.requireCurrentUser()).thenReturn(user);
        when(user.id()).thenReturn(userId);
    }

    @Test
    void updateCommission_artistShouldProposeTerms() {
        CommissionRequest commission = createTestCommission();
        UUID commissionId = commission.getId();

        givenCurrentUser(artistId);
        when(commissionRepository.findById(commissionId))
                .thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UpdateCommissionRequest update = new UpdateCommissionRequest(
                UpdateCommissionRequest.Action.PROPOSE_TERMS,
                new BigDecimal("4500.00"), null, null
        );

        CommissionResponse response =
                commissionService.updateCommission(commissionId, update);

        assertThat(response.status()).isEqualTo(CommissionStatus.PROPOSED);
        assertThat(response.proposedPriceEtb()).isEqualByComparingTo("4500.00");
    }

    @Test
    void updateCommission_buyerShouldAcceptProposedTerms() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        UUID commissionId = commission.getId();

        givenCurrentUser(buyerId);
        when(commissionRepository.findById(commissionId))
                .thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UpdateCommissionRequest update = new UpdateCommissionRequest(
                UpdateCommissionRequest.Action.ACCEPT, null, null, null
        );

        CommissionResponse response =
                commissionService.updateCommission(commissionId, update);

        assertThat(response.status()).isEqualTo(CommissionStatus.AGREED);
    }

    @Test
    void updateCommission_artistShouldUpdateProgress() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        commission.acceptTerms();
        UUID commissionId = commission.getId();

        givenCurrentUser(artistId);
        when(commissionRepository.findById(commissionId))
                .thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UpdateCommissionRequest update = new UpdateCommissionRequest(
                UpdateCommissionRequest.Action.UPDATE_PROGRESS,
                null, "Initial sketch completed.", null
        );

        CommissionResponse response =
                commissionService.updateCommission(commissionId, update);

        assertThat(response.status()).isEqualTo(CommissionStatus.IN_PROGRESS);
        assertThat(commission.getProgressNote())
                .isEqualTo("Initial sketch completed.");
    }

    @Test
    void updateCommission_buyerShouldNotProposeTerms() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        commission.acceptTerms();
        UUID commissionId = commission.getId();

        givenCurrentUser(buyerId);
        when(commissionRepository.findById(commissionId))
                .thenReturn(Optional.of(commission));

        UpdateCommissionRequest update = new UpdateCommissionRequest(
                UpdateCommissionRequest.Action.PROPOSE_TERMS,
                new BigDecimal("4500.00"), null, null
        );

        assertThatThrownBy(
                () -> commissionService.updateCommission(commissionId, update)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("assigned artist");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void updateCommission_shouldRejectInvalidStatusTransition() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        commission.acceptTerms();
        UUID commissionId = commission.getId();

        givenCurrentUser(buyerId);
        when(commissionRepository.findById(commissionId))
                .thenReturn(Optional.of(commission));

        UpdateCommissionRequest update = new UpdateCommissionRequest(
                UpdateCommissionRequest.Action.ACCEPT, null, null, null
        );

        assertThatThrownBy(
                () -> commissionService.updateCommission(commissionId, update)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("current status");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void updateCommission_participantShouldCancelCommission() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        commission.acceptTerms();
        UUID commissionId = commission.getId();

        givenCurrentUser(buyerId);
        when(commissionRepository.findById(commissionId))
                .thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UpdateCommissionRequest update = new UpdateCommissionRequest(
                UpdateCommissionRequest.Action.REQUEST_CANCELLATION, null, null, "Changed plans"
        );

        CommissionResponse response =
                commissionService.updateCommission(commissionId, update);

        assertThat(response.status()).isEqualTo(CommissionStatus.CANCELLATION_REQUESTED);
    }

    @Test
    void updateCommission_shouldRejectMissingCommission() {
        UUID commissionId = UUID.randomUUID();
        givenCurrentUser(buyerId);

        when(commissionRepository.findById(commissionId))
                .thenReturn(Optional.empty());

        UpdateCommissionRequest update = new UpdateCommissionRequest(
                UpdateCommissionRequest.Action.REQUEST_CANCELLATION, null, null, "Changed plans"
        );

        assertThatThrownBy(
                () -> commissionService.updateCommission(commissionId, update)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("not found");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void updateCommission_shouldRejectNonParticipant() {
        CommissionRequest commission = createTestCommission();
        UUID commissionId = commission.getId();

        givenCurrentUser(UUID.randomUUID());

        when(commissionRepository.findById(commissionId))
                .thenReturn(Optional.of(commission));

        UpdateCommissionRequest update = new UpdateCommissionRequest(
                UpdateCommissionRequest.Action.REQUEST_CANCELLATION, null, null, "Changed plans"
        );

        assertThatThrownBy(
                () -> commissionService.updateCommission(commissionId, update)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("not a participant");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void updateCommission_shouldRejectProposedPriceBelowMinimum() {
        CommissionRequest commission = createTestCommission();
        UUID commissionId = commission.getId();

        givenCurrentUser(artistId);

        when(commissionRepository.findById(commissionId))
                .thenReturn(Optional.of(commission));

        UpdateCommissionRequest update = new UpdateCommissionRequest(
                UpdateCommissionRequest.Action.PROPOSE_TERMS,
                new BigDecimal("99.00"), null, null
        );

        assertThatThrownBy(
                () -> commissionService.updateCommission(commissionId, update)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("at least ETB 100");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void updateCommission_shouldRejectRepeatedCancellation() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        commission.acceptTerms();
        commission.requestCancellation(buyerId, "Already requested");

        UUID commissionId = commission.getId();
        givenCurrentUser(buyerId);

        when(commissionRepository.findById(commissionId))
                .thenReturn(Optional.of(commission));

        UpdateCommissionRequest update = new UpdateCommissionRequest(
                UpdateCommissionRequest.Action.REQUEST_CANCELLATION, null, null, "Changed plans"
        );

        assertThatThrownBy(
                () -> commissionService.updateCommission(commissionId, update)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("current status");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void cancellationShouldRequireOtherParticipantApproval() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        commission.acceptTerms();

        UUID commissionId = commission.getId();

        when(commissionRepository.findById(commissionId))
                .thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        givenCurrentUser(buyerId);

        UpdateCommissionRequest requestCancellation =
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.REQUEST_CANCELLATION,
                        null, null, "Changed plans"
                );

        CommissionResponse requested = commissionService.updateCommission(
                commissionId, requestCancellation
        );

        assertThat(requested.status())
                .isEqualTo(CommissionStatus.CANCELLATION_REQUESTED);
        assertThat(commission.getCancellationRequestedBy()).isEqualTo(buyerId);

        givenCurrentUser(artistId);

        UpdateCommissionRequest acceptCancellation =
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.ACCEPT_CANCELLATION,
                        null, null, null
                );

        CommissionResponse accepted = commissionService.updateCommission(
                commissionId, acceptCancellation
        );

        assertThat(accepted.status()).isEqualTo(CommissionStatus.CANCELLED);
    }

    @Test
    void rejectedCancellationShouldRestorePreviousStatus() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        commission.acceptTerms();

        UUID commissionId = commission.getId();

        when(commissionRepository.findById(commissionId))
                .thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        givenCurrentUser(buyerId);

        commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.REQUEST_CANCELLATION,
                        null, null, "Changed plans"
                )
        );

        givenCurrentUser(artistId);

        CommissionResponse rejected = commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.REJECT_CANCELLATION,
                        null, null, null
                )
        );

        assertThat(rejected.status()).isEqualTo(CommissionStatus.AGREED);
        assertThat(commission.getPreviousStatus()).isNull();
        assertThat(commission.getCancellationRequestedBy()).isNull();
        assertThat(commission.getCancellationReason()).isNull();
    }

    @Test
    void artistAndBuyerShouldCompleteCommissionInTwoSteps() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        commission.acceptTerms();

        UUID commissionId = commission.getId();

        when(commissionRepository.findById(commissionId))
                .thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        givenCurrentUser(artistId);

        CommissionResponse submitted = commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.MARK_COMPLETED,
                        null, null, null
                )
        );

        assertThat(submitted.status())
                .isEqualTo(CommissionStatus.AWAITING_BUYER_CONFIRMATION);

        givenCurrentUser(buyerId);

        CommissionResponse confirmed = commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.CONFIRM_COMPLETION,
                        null, null, null
                )
        );

        assertThat(confirmed.status()).isEqualTo(CommissionStatus.COMPLETED);
    }

    @Test
    void commissionDetailsShouldReturnHistoryForParticipant() {
        CommissionRequest commission = createTestCommission();
        UUID commissionId = commission.getId();

        givenCurrentUser(buyerId);

        when(commissionRepository.findById(commissionId))
                .thenReturn(Optional.of(commission));

        com.artcenter.sales.domain.CommissionHistory history =
                new com.artcenter.sales.domain.CommissionHistory(
                        UUID.randomUUID(),
                        commissionId,
                        buyerId,
                        "CREATED",
                        null,
                        "REQUESTED",
                        "Commission created."
                );

        when(historyRepository
                .findAllByCommissionIdOrderByCreatedAtAscIdAsc(commissionId))
                .thenReturn(java.util.List.of(history));

        var detail = commissionService.getCommissionDetails(commissionId);

        assertThat(detail.commission().id()).isEqualTo(commissionId);
        assertThat(detail.history()).hasSize(1);
        assertThat(detail.history().get(0).eventType()).isEqualTo("CREATED");
        assertThat(detail.history().get(0).actorId()).isEqualTo(buyerId);
    }
}
