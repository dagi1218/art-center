
package com.artcenter.sales.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistProfile;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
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
}
