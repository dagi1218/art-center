package com.artcenter.sales.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.ArtistCommissionEligibilityPort;
import com.artcenter.identity.application.ArtistCommissionEligibilityPort.CommissionEligibility;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.sales.api.CommissionResponse;
import com.artcenter.sales.api.CreateCommissionRequest;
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
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                artistId, "artist@example.com", true, true, "ACTIVE", Set.of("BUYER", "ARTIST")
        ));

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
}
