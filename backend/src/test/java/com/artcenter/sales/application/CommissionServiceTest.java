package com.artcenter.sales.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.ArtistCommissionEligibilityPort;
import com.artcenter.identity.application.ArtistCommissionEligibilityPort.CommissionEligibility;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.sales.api.CommissionResponse;
import com.artcenter.sales.api.CreateCommissionRequest;
import com.artcenter.sales.api.UpdateCommissionRequest;
import com.artcenter.sales.domain.CommissionHistory;
import com.artcenter.sales.domain.CommissionRequest;
import com.artcenter.sales.domain.CommissionStatus;
import com.artcenter.sales.infrastructure.CommissionHistoryRepository;
import com.artcenter.sales.infrastructure.CommissionRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
    private ArtistCommissionEligibilityPort artistEligibilityPort;

    @InjectMocks
    private CommissionService commissionService;

    private UUID buyerId;
    private UUID artistId;
    private CreateCommissionRequest request;
    private AuthenticatedUserSummary buyer;

    @BeforeEach
    void setUp() {
        buyerId = UUID.randomUUID();
        artistId = UUID.randomUUID();
        buyer = new AuthenticatedUserSummary(
                buyerId, "buyer@example.com", true, true, "ACTIVE", Set.of("BUYER")
        );
        request = new CreateCommissionRequest(
                artistId,
                "I would like a custom portrait of my family.",
                new BigDecimal("5000.00"),
                LocalDate.now().plusDays(30)
        );
    }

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
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                userId, "user@example.com", true, true, "ACTIVE", Set.of("BUYER", "ARTIST")
        ));
    }

    @Test
    void createCommission_shouldCreateRequestSuccessfully() {
        when(currentUserPort.requireCurrentUser()).thenReturn(buyer);
        when(artistEligibilityPort.checkEligibility(artistId)).thenReturn(CommissionEligibility.ELIGIBLE);
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CommissionResponse response = commissionService.createCommission(request);

        assertThat(response).isNotNull();
        assertThat(response.buyerId()).isEqualTo(buyerId);
        assertThat(response.artistId()).isEqualTo(artistId);
        assertThat(response.status()).isEqualTo(CommissionStatus.REQUESTED);
        assertThat(response.budgetEtb()).isEqualByComparingTo("5000.00");
        verify(commissionRepository).save(any(CommissionRequest.class));
        verify(historyRepository).save(any(CommissionHistory.class));
        verify(eventPublisher).publishEvent(any(Object.class));
    }

    @Test
    void createCommission_shouldRejectInactiveBuyerAccount() {
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                buyerId, "buyer@example.com", true, true, "SUSPENDED", Set.of("BUYER")
        ));

        assertThatThrownBy(() -> commissionService.createCommission(request))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("active");

        verifyNoInteractions(artistEligibilityPort);
        verify(commissionRepository, never()).save(any());
    }

    @Test
    void createCommission_shouldRejectPastTargetDate() {
        when(currentUserPort.requireCurrentUser()).thenReturn(buyer);
        CreateCommissionRequest pastDateRequest = new CreateCommissionRequest(
                artistId,
                "I would like a custom portrait of my family.",
                new BigDecimal("5000.00"),
                LocalDate.now().minusDays(1)
        );

        assertThatThrownBy(() -> commissionService.createCommission(pastDateRequest))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("past");

        verifyNoInteractions(artistEligibilityPort);
        verify(commissionRepository, never()).save(any());
    }

    @Test
    void createCommission_shouldRejectSelfRequest() {
        givenCurrentUser(artistId);

        assertThatThrownBy(() -> commissionService.createCommission(request))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("yourself");

        verifyNoInteractions(artistEligibilityPort);
        verify(commissionRepository, never()).save(any());
    }

    @Test
    void createCommission_shouldRejectUnapprovedArtist() {
        when(currentUserPort.requireCurrentUser()).thenReturn(buyer);
        when(artistEligibilityPort.checkEligibility(artistId)).thenReturn(CommissionEligibility.NOT_APPROVED);

        assertThatThrownBy(() -> commissionService.createCommission(request))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("approved artist");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void createCommission_shouldRejectInactiveArtistRole() {
        when(currentUserPort.requireCurrentUser()).thenReturn(buyer);
        when(artistEligibilityPort.checkEligibility(artistId)).thenReturn(CommissionEligibility.ROLE_INACTIVE);

        assertThatThrownBy(() -> commissionService.createCommission(request))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("active artist role");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void createCommission_shouldRejectArtistNotAcceptingCommissions() {
        when(currentUserPort.requireCurrentUser()).thenReturn(buyer);
        when(artistEligibilityPort.checkEligibility(artistId))
                .thenReturn(CommissionEligibility.NOT_ACCEPTING_COMMISSIONS);

        assertThatThrownBy(() -> commissionService.createCommission(request))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("not currently accepting");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void updateCommission_artistShouldProposeTerms() {
        CommissionRequest commission = createTestCommission();
        UUID commissionId = commission.getId();

        givenCurrentUser(artistId);
        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CommissionResponse response = commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.PROPOSE_TERMS,
                        new BigDecimal("4500.00"), null, null
                )
        );

        assertThat(response.status()).isEqualTo(CommissionStatus.PROPOSED);
        assertThat(response.proposedPriceEtb()).isEqualByComparingTo("4500.00");
    }

    @Test
    void updateCommission_buyerShouldAcceptProposedTerms() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        UUID commissionId = commission.getId();

        givenCurrentUser(buyerId);
        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CommissionResponse response = commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(UpdateCommissionRequest.Action.ACCEPT, null, null, null)
        );

        assertThat(response.status()).isEqualTo(CommissionStatus.AGREED);
    }

    @Test
    void artistCanDeclineARequestedCommission() {
        CommissionRequest commission = createTestCommission();
        UUID commissionId = commission.getId();
        givenCurrentUser(artistId);
        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CommissionResponse response = commissionService.updateCommission(
                commissionId, new UpdateCommissionRequest(UpdateCommissionRequest.Action.DECLINE, null, null, null));

        assertThat(response.status()).isEqualTo(CommissionStatus.DECLINED);
        verify(historyRepository).save(org.mockito.ArgumentMatchers.argThat(history ->
                history.getEventType().equals("REQUEST_DECLINED")));
    }

    @Test
    void buyerCanDeclineProposedTerms() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        UUID commissionId = commission.getId();
        givenCurrentUser(buyerId);
        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CommissionResponse response = commissionService.updateCommission(
                commissionId, new UpdateCommissionRequest(UpdateCommissionRequest.Action.DECLINE, null, null, null));

        assertThat(response.status()).isEqualTo(CommissionStatus.DECLINED);
        verify(historyRepository).save(org.mockito.ArgumentMatchers.argThat(history ->
                history.getEventType().equals("PROPOSAL_DECLINED")));
    }

    @Test
    void updateCommission_artistShouldUpdateProgress() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        commission.acceptTerms();
        UUID commissionId = commission.getId();

        givenCurrentUser(artistId);
        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CommissionResponse response = commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.UPDATE_PROGRESS,
                        null, "Initial sketch completed.", null
                )
        );

        assertThat(response.status()).isEqualTo(CommissionStatus.IN_PROGRESS);
        assertThat(commission.getProgressNote()).isEqualTo("Initial sketch completed.");
    }

    @Test
    void updateCommission_buyerShouldNotProposeTerms() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        commission.acceptTerms();
        UUID commissionId = commission.getId();

        givenCurrentUser(buyerId);
        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));

        assertThatThrownBy(() -> commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.PROPOSE_TERMS,
                        new BigDecimal("4500.00"), null, null
                )
        )).isInstanceOf(DomainException.class)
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
        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));

        assertThatThrownBy(() -> commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(UpdateCommissionRequest.Action.ACCEPT, null, null, null)
        )).isInstanceOf(DomainException.class)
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
        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CommissionResponse response = commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.REQUEST_CANCELLATION, null, null, "Changed plans"
                )
        );

        assertThat(response.status()).isEqualTo(CommissionStatus.CANCELLATION_REQUESTED);
    }

    @Test
    void updateCommission_shouldRejectMissingCommission() {
        UUID commissionId = UUID.randomUUID();
        givenCurrentUser(buyerId);
        when(commissionRepository.findById(commissionId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.REQUEST_CANCELLATION, null, null, "Changed plans"
                )
        )).isInstanceOf(DomainException.class)
                .hasMessageContaining("not found");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void updateCommission_shouldRejectNonParticipant() {
        CommissionRequest commission = createTestCommission();
        UUID commissionId = commission.getId();

        givenCurrentUser(UUID.randomUUID());
        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));

        assertThatThrownBy(() -> commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.REQUEST_CANCELLATION, null, null, "Changed plans"
                )
        )).isInstanceOf(DomainException.class)
                .hasMessageContaining("not a participant");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void updateCommission_shouldRejectProposedPriceBelowMinimum() {
        CommissionRequest commission = createTestCommission();
        UUID commissionId = commission.getId();

        givenCurrentUser(artistId);
        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));

        assertThatThrownBy(() -> commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.PROPOSE_TERMS,
                        new BigDecimal("99.00"), null, null
                )
        )).isInstanceOf(DomainException.class)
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
        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));

        assertThatThrownBy(() -> commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.REQUEST_CANCELLATION, null, null, "Changed plans"
                )
        )).isInstanceOf(DomainException.class)
                .hasMessageContaining("current status");

        verify(commissionRepository, never()).save(any());
    }

    @Test
    void cancellationShouldRequireOtherParticipantApproval() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        commission.acceptTerms();
        UUID commissionId = commission.getId();

        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        givenCurrentUser(buyerId);
        CommissionResponse requested = commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.REQUEST_CANCELLATION, null, null, "Changed plans"
                )
        );
        assertThat(requested.status()).isEqualTo(CommissionStatus.CANCELLATION_REQUESTED);
        assertThat(commission.getCancellationRequestedBy()).isEqualTo(buyerId);

        givenCurrentUser(artistId);
        CommissionResponse accepted = commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.ACCEPT_CANCELLATION, null, null, null
                )
        );
        assertThat(accepted.status()).isEqualTo(CommissionStatus.CANCELLED);
    }

    @Test
    void rejectedCancellationShouldRestorePreviousStatus() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        commission.acceptTerms();
        UUID commissionId = commission.getId();

        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        givenCurrentUser(buyerId);
        commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.REQUEST_CANCELLATION, null, null, "Changed plans"
                )
        );

        givenCurrentUser(artistId);
        CommissionResponse rejected = commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.REJECT_CANCELLATION, null, null, null
                )
        );
        assertThat(rejected.status()).isEqualTo(CommissionStatus.AGREED);
        assertThat(commission.getPreviousStatus()).isNull();
        assertThat(commission.getCancellationRequestedBy()).isNull();
        assertThat(commission.getCancellationReason()).isNull();
    }

    @Test
    void commissionCompletionCannotBeConfirmedByBuyerAlone() {
        CommissionRequest commission = createTestCommission();
        commission.proposeTerms(new BigDecimal("4500.00"));
        commission.acceptTerms();
        UUID commissionId = commission.getId();

        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));
        when(commissionRepository.save(any(CommissionRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        givenCurrentUser(artistId);
        CommissionResponse submitted = commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.MARK_COMPLETED, null, null, null
                )
        );
        assertThat(submitted.status()).isEqualTo(CommissionStatus.AWAITING_BUYER_CONFIRMATION);

        givenCurrentUser(buyerId);
        assertThatThrownBy(() -> commissionService.updateCommission(
                commissionId,
                new UpdateCommissionRequest(
                        UpdateCommissionRequest.Action.CONFIRM_COMPLETION, null, null, null
                )
        )).isInstanceOf(DomainException.class)
                .hasMessageContaining("both participants");
        assertThat(commission.getStatus()).isEqualTo(CommissionStatus.AWAITING_BUYER_CONFIRMATION);
    }

    @Test
    void commissionDetailsShouldReturnHistoryForParticipant() {
        CommissionRequest commission = createTestCommission();
        UUID commissionId = commission.getId();

        givenCurrentUser(buyerId);
        when(commissionRepository.findById(commissionId)).thenReturn(Optional.of(commission));
        when(historyRepository.findAllByCommissionIdOrderByCreatedAtAscIdAsc(commissionId))
                .thenReturn(List.of(new CommissionHistory(
                        UUID.randomUUID(), commissionId, buyerId,
                        "CREATED", null, "REQUESTED", "Commission created."
                )));

        var detail = commissionService.getCommissionDetails(commissionId);

        assertThat(detail.commission().id()).isEqualTo(commissionId);
        assertThat(detail.history()).hasSize(1);
        assertThat(detail.history().get(0).eventType()).isEqualTo("CREATED");
        assertThat(detail.history().get(0).actorId()).isEqualTo(buyerId);
    }
}
