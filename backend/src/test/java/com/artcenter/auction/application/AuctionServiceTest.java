
package com.artcenter.auction.application;

import com.artcenter.auction.api.AuctionResponse;
import com.artcenter.auction.api.CreateAuctionRequest;
import com.artcenter.auction.api.ExtendAuctionRequest;
import com.artcenter.auction.api.UpdateAuctionPricingRequest;
import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionStatus;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.auction.infrastructure.BidRepository;
import com.artcenter.sales.application.SalesCommitmentPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.artwork.application.ArtworkStatusService;
import com.artcenter.artwork.application.ArtworkVisibilityPolicy;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuctionServiceTest {

    @Mock
    private AuctionRepository auctionRepository;

    @Mock
    private ArtworkRepository artworkRepository;

    @Mock
    private CurrentUserPort currentUserPort;

    @Mock
    private AuctionPricingValidator pricingValidator;

    @Mock
    private ArtworkStatusService artworkStatusService;

    @Spy
    private ArtworkVisibilityPolicy visibilityPolicy = new ArtworkVisibilityPolicy();

        @Mock
        private BidRepository bidRepository;

        @Mock
        private SalesCommitmentPort salesCommitmentPort;

        @Mock
        private AuditTrailPort auditTrail;

        @Mock
        private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private AuctionService auctionService;

    private UUID artistId;
    private UUID artworkId;
    private AuthenticatedUserSummary artist;
    private Artwork artwork;
    private CreateAuctionRequest request;

    @BeforeEach
    void setUp() {
        artistId = UUID.randomUUID();
        artworkId = UUID.randomUUID();

        artist = mock(AuthenticatedUserSummary.class);
        artwork = mock(Artwork.class);

        request = new CreateAuctionRequest(
                artworkId,
                new BigDecimal("100.00"),
                new BigDecimal("150.00"),
                new BigDecimal("200.00"),
                new BigDecimal("5.00"),
                Instant.now().plusSeconds(3600),
                Instant.now().plusSeconds(86400)
        );
    }

    // Common authenticated artist setup.
    private void givenEligibleArtist() {
        when(currentUserPort.requireCurrentUser()).thenReturn(artist);
        when(artist.id()).thenReturn(artistId);
        when(artist.hasRole("ARTIST")).thenReturn(true);
    }

    // Common eligible artwork setup.
    private void givenEligibleArtwork() {
        when(artwork.getId()).thenReturn(artworkId);
        when(artwork.getLifecycleState())
                .thenReturn(LifecycleState.PUBLISHED);
        when(artwork.getVisibility())
                .thenReturn(Visibility.PUBLIC);
        when(artwork.getCommercialStatus())
                .thenReturn("Available");

        when(artworkRepository.findByIdAndArtistIdForUpdate(
                artworkId, artistId
        )).thenReturn(Optional.of(artwork));
    }

    private Auction createPendingAuction() {
        return Auction.create(
                UUID.randomUUID(),
                artworkId,
                artistId,
                new BigDecimal("100.00"),
                new BigDecimal("150.00"),
                new BigDecimal("200.00"),
                new BigDecimal("5.00"),
                Instant.now().plusSeconds(3600),
                Instant.now().plusSeconds(86400)
        );
    }

    private UpdateAuctionPricingRequest createPricingUpdateRequest() {
        return new UpdateAuctionPricingRequest(
                new BigDecimal("120.00"),
                new BigDecimal("180.00"),
                new BigDecimal("250.00"),
                new BigDecimal("10.00")
        );
    }

    @Test
    void createAuction_shouldCreateAuctionSuccessfully() {

        givenEligibleArtist();
        givenEligibleArtwork();

        when(auctionRepository.existsByArtworkIdAndStatusIn(eq(artworkId), anyList()))
                .thenReturn(false);

        when(auctionRepository.save(any(Auction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AuctionResponse response = auctionService.createAuction(request);

        assertThat(response).isNotNull();
        assertThat(response.artworkId()).isEqualTo(artworkId);
        assertThat(response.artistId()).isEqualTo(artistId);
        assertThat(response.status().name()).isEqualTo("PENDING_REVIEW");

        verify(pricingValidator).validate(
                request.startingPrice(),
                request.reservePrice(),
                request.buyNowPrice(),
                request.bidIncrement()
        );

        verify(auctionRepository).save(any(Auction.class));
    }

    @Test
    void createAuction_shouldRejectNonArtist() {

        when(currentUserPort.requireCurrentUser()).thenReturn(artist);
        when(artist.hasRole("ARTIST")).thenReturn(false);

        assertThatThrownBy(() -> auctionService.createAuction(request))
                .isInstanceOf(RuntimeException.class);

        verifyNoInteractions(artworkRepository);
        verify(auctionRepository, never()).save(any());
    }

    @Test
    void createAuction_shouldRejectArtworkNotFoundOrNotOwned() {

        givenEligibleArtist();

        when(artworkRepository.findByIdAndArtistIdForUpdate(
                artworkId, artistId
        )).thenReturn(Optional.empty());

        assertThatThrownBy(() -> auctionService.createAuction(request))
                .isInstanceOf(RuntimeException.class);

        verify(auctionRepository, never()).save(any());
    }

    @Test
    void createAuction_shouldRejectUnpublishedArtwork() {

        givenEligibleArtist();

        when(artworkRepository.findByIdAndArtistIdForUpdate(
                artworkId, artistId
        )).thenReturn(Optional.of(artwork));

        when(artwork.getLifecycleState())
                .thenReturn(LifecycleState.DRAFT);

        assertThatThrownBy(() -> auctionService.createAuction(request))
                .isInstanceOf(RuntimeException.class);

        verify(auctionRepository, never()).save(any());
    }

    @Test
    void createAuction_shouldRejectModerationRestrictedArtwork() {

        givenEligibleArtist();

        when(artworkRepository.findByIdAndArtistIdForUpdate(
                artworkId, artistId
        )).thenReturn(Optional.of(artwork));

        when(artwork.getLifecycleState())
                .thenReturn(LifecycleState.PUBLISHED);

        when(artwork.isModerationRestricted())
                .thenReturn(true);

        assertThatThrownBy(() -> auctionService.createAuction(request))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("restricted by moderation");

        verify(auctionRepository, never()).save(any());
        verify(pricingValidator, never())
                .validate(any(), any(), any(), any());
        }

    @Test
    void createAuction_shouldRejectArtworkAlreadyInAuction() {

        givenEligibleArtist();
        givenEligibleArtwork();

        when(auctionRepository.existsByArtworkIdAndStatusIn(eq(artworkId), anyList()))
                .thenReturn(true);

        assertThatThrownBy(() -> auctionService.createAuction(request))
                .isInstanceOf(RuntimeException.class);

        verify(auctionRepository, never()).save(any());
    }


    @Test
    void createAuction_shouldRejectPrivateArtwork() {

        givenEligibleArtist();

        when(artworkRepository.findByIdAndArtistIdForUpdate(
                artworkId, artistId
        )).thenReturn(Optional.of(artwork));

        when(artwork.getLifecycleState())
                .thenReturn(LifecycleState.PUBLISHED);

        when(artwork.getVisibility())
                .thenReturn(Visibility.PRIVATE);

        assertThatThrownBy(() -> auctionService.createAuction(request))
                .isInstanceOf(RuntimeException.class);

        verify(auctionRepository, never()).save(any());
    }

    @Test
    void createAuction_shouldRejectInvalidSchedule() {

        givenEligibleArtist();
        givenEligibleArtwork();

        CreateAuctionRequest invalidRequest = new CreateAuctionRequest(
                artworkId,
                new BigDecimal("100.00"),
                new BigDecimal("150.00"),
                new BigDecimal("200.00"),
                new BigDecimal("5.00"),
                Instant.now().plusSeconds(86400),
                Instant.now().plusSeconds(3600)
        );

        assertThatThrownBy(
                () -> auctionService.createAuction(invalidRequest)
        ).isInstanceOf(RuntimeException.class);

        verify(auctionRepository, never()).save(any());
    }

    @Test
    void createAuction_shouldRejectPricingWhenValidatorFails() {

        givenEligibleArtist();
        givenEligibleArtwork();

        doThrow(new RuntimeException("Invalid auction pricing"))
                .when(pricingValidator)
                .validate(
                        request.startingPrice(),
                        request.reservePrice(),
                        request.buyNowPrice(),
                        request.bidIncrement()
                );

        assertThatThrownBy(() -> auctionService.createAuction(request))
                .hasMessageContaining("Invalid auction pricing");

        verify(auctionRepository, never()).save(any());
    }


    @Test
    void approveAuction_shouldApprovePendingAuctionSuccessfully() {
        UUID auctionId = UUID.randomUUID();
        AuthenticatedUserSummary admin = mock(AuthenticatedUserSummary.class);
        Auction auction = createPendingAuction();

        when(currentUserPort.requireCurrentUser()).thenReturn(admin);
        when(admin.hasRole("ADMIN")).thenReturn(true);
        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));
        when(auctionRepository.save(any(Auction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AuctionResponse response = auctionService.approveAuction(auctionId);

        assertThat(response.status()).isEqualTo(AuctionStatus.APPROVED);
        verify(auctionRepository).save(auction);
        verify(auditTrail).record(admin.id(), "AUCTION_APPROVED", "AUCTION", auctionId.toString(),
                "PENDING_REVIEW", "APPROVED", "Auction listing approved.");
    }

    @Test
    void rejectAuction_shouldRejectPendingAuctionSuccessfully() {
        UUID auctionId = UUID.randomUUID();
        AuthenticatedUserSummary admin = mock(AuthenticatedUserSummary.class);
        Auction auction = createPendingAuction();

        when(currentUserPort.requireCurrentUser()).thenReturn(admin);
        when(admin.hasRole("ADMIN")).thenReturn(true);
        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));
        when(auctionRepository.save(any(Auction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AuctionResponse response = auctionService.rejectAuction(auctionId);

        assertThat(response.status()).isEqualTo(AuctionStatus.REJECTED);
        verify(auctionRepository).save(auction);
        verify(auditTrail).record(admin.id(), "AUCTION_REJECTED", "AUCTION", auctionId.toString(),
                "PENDING_REVIEW", "REJECTED", "Auction listing rejected.");
    }

    @Test
    void cancelAuction_allowsArtistWhenNoValidBidsAndRetainsReason() {
        UUID auctionId = UUID.randomUUID();
        Auction auction = createPendingAuction();
        givenEligibleArtist();
        when(auctionRepository.findByIdForUpdate(auctionId)).thenReturn(Optional.of(auction));
        when(bidRepository.existsByAuctionIdAndStatus(auctionId, com.artcenter.auction.domain.BidStatus.ACTIVE))
                .thenReturn(false);

        AuctionResponse response = auctionService.cancelAuction(auctionId, "Artist withdrew listing");

        assertThat(response.status()).isEqualTo(AuctionStatus.CANCELLED);
        assertThat(auction.getCancellationReason()).isEqualTo("Artist withdrew listing");
        assertThat(auction.getCancelledAt()).isNotNull();
        verify(artworkStatusService).transitionAuctionFromSchedule(
                artworkId, com.artcenter.artwork.domain.AuctionParticipationStatus.CANCELLED,
                artistId, "Artist withdrew listing");
    }

    @Test
    void cancelAuctionRequiresAdminWhenAuctionHasActiveBids() {
        UUID auctionId = UUID.randomUUID();
        Auction auction = createPendingAuction();
        givenEligibleArtist();
        when(auctionRepository.findByIdForUpdate(auctionId)).thenReturn(Optional.of(auction));
        when(bidRepository.existsByAuctionIdAndStatus(auctionId, com.artcenter.auction.domain.BidStatus.ACTIVE))
                .thenReturn(true);

        assertThatThrownBy(() -> auctionService.cancelAuction(auctionId, "Need to cancel"))
                .isInstanceOf(DomainException.class).hasMessageContaining("requires administrator approval");
        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.PENDING_REVIEW);
    }

        @Test
        void administratorCanCancelAuctionWithActiveBids() {
                UUID auctionId = UUID.randomUUID();
                Auction auction = createPendingAuction();
                AuthenticatedUserSummary admin = mock(AuthenticatedUserSummary.class);
                when(currentUserPort.requireCurrentUser()).thenReturn(admin);
                when(admin.id()).thenReturn(UUID.randomUUID());
                when(admin.hasRole("ADMIN")).thenReturn(true);
                when(admin.hasRole("ARTIST")).thenReturn(false);
                when(auctionRepository.findByIdForUpdate(auctionId)).thenReturn(Optional.of(auction));
                when(bidRepository.existsByAuctionIdAndStatus(auctionId, com.artcenter.auction.domain.BidStatus.ACTIVE))
                                .thenReturn(true);

                AuctionResponse response = auctionService.cancelAuction(auctionId, "Approved by administrator");

                assertThat(response.status()).isEqualTo(AuctionStatus.CANCELLED);
                assertThat(auction.getCancelledBy()).isEqualTo(admin.id());
        }

    @Test
    void adminCanPauseAndRecoverAuctionWithoutLosingAcceptedBidState() {
        UUID auctionId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        AuthenticatedUserSummary admin = mock(AuthenticatedUserSummary.class);
        Auction auction = createPendingAuction();
        auction.approve();
        auction.schedule();
        auction.activate();
        Instant originalStart = auction.getStartsAt();
        Instant originalEnd = auction.getEndsAt();
        when(currentUserPort.requireCurrentUser()).thenReturn(admin);
        when(admin.id()).thenReturn(adminId);
        when(admin.hasRole("ADMIN")).thenReturn(true);
        when(auctionRepository.findByIdForUpdate(auctionId)).thenReturn(Optional.of(auction));

        AuctionResponse paused = auctionService.pauseAuction(auctionId, "Connectivity instability");

        assertThat(paused.status()).isEqualTo(AuctionStatus.PAUSED);
        assertThat(auction.getPausedFromStatus()).isEqualTo(AuctionStatus.ACTIVE);
        when(auctionRepository.findByIdForUpdate(auctionId)).thenReturn(Optional.of(auction));

        AuctionResponse recovered = auctionService.recoverAuction(auctionId, "Connectivity restored");

        assertThat(recovered.status()).isEqualTo(AuctionStatus.ACTIVE);
        assertThat(auction.getStartsAt()).isAfterOrEqualTo(originalStart);
        assertThat(auction.getEndsAt()).isAfterOrEqualTo(originalEnd);
        assertThat(auction.getPausedAt()).isNull();
        verify(auditTrail).record(adminId, "AUCTION_PAUSED", "AUCTION", auctionId.toString(),
                "ACTIVE", "PAUSED", "Connectivity instability");
        verify(auditTrail).record(eq(adminId), eq("AUCTION_RECOVERED"), eq("AUCTION"), eq(auctionId.toString()),
                eq("PAUSED"), eq("ACTIVE"), contains("Connectivity restored"));
        verify(eventPublisher, atLeast(2)).publishEvent(any(com.artcenter.communication.application.PlatformNotificationEvent.class));
    }

    @Test
    void pauseAuctionRequiresAdministrator() {
        UUID auctionId = UUID.randomUUID();
        when(currentUserPort.requireCurrentUser()).thenReturn(artist);
        when(artist.hasRole("ADMIN")).thenReturn(false);

        assertThatThrownBy(() -> auctionService.pauseAuction(auctionId, "Outage"))
                .isInstanceOf(DomainException.class).hasMessageContaining("administrators");
        verify(auctionRepository, never()).findByIdForUpdate(any());
    }

    @Test
    void adminCanExtendScheduledAuctionAndRecordsReason() {
        UUID auctionId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        AuthenticatedUserSummary admin = mock(AuthenticatedUserSummary.class);
        Auction auction = createPendingAuction();
        auction.approve();
        auction.schedule();
        Instant requestedEnd = auction.getEndsAt().plusSeconds(3600);
        when(currentUserPort.requireCurrentUser()).thenReturn(admin);
        when(admin.id()).thenReturn(adminId);
        when(admin.hasRole("ADMIN")).thenReturn(true);
        when(auctionRepository.findByIdForUpdate(auctionId)).thenReturn(Optional.of(auction));

        AuctionResponse response = auctionService.extendAuction(auctionId,
                new ExtendAuctionRequest(requestedEnd, "Late outage reports"));

        assertThat(response.endsAt()).isEqualTo(requestedEnd);
        verify(auditTrail).record(adminId, "AUCTION_EXTENDED", "AUCTION", auctionId.toString(),
                requestedEnd.minusSeconds(3600).toString(), requestedEnd.toString(), "Late outage reports");
    }

    @Test
    void activeAuctionRecoveryRequiresExtensionIfItsAdjustedEndHasElapsed() {
        UUID auctionId = UUID.randomUUID();
        AuthenticatedUserSummary admin = mock(AuthenticatedUserSummary.class);
        Auction auction = Auction.create(UUID.randomUUID(), artworkId, artistId,
                new BigDecimal("100"), new BigDecimal("150"), null, new BigDecimal("5"),
                Instant.now().minusSeconds(7200), Instant.now().minusSeconds(3600));
        auction.approve();
        auction.activate();
        auction.pause(Instant.now().minusSeconds(1800));
        when(currentUserPort.requireCurrentUser()).thenReturn(admin);
        when(admin.hasRole("ADMIN")).thenReturn(true);
        when(auctionRepository.findByIdForUpdate(auctionId)).thenReturn(Optional.of(auction));

        assertThatThrownBy(() -> auctionService.recoverAuction(auctionId, "Network recovered"))
                .isInstanceOf(DomainException.class).hasMessageContaining("Extend it before recovery");
        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.PAUSED);
    }

        @Test
        void createAuctionRejectsActiveReservationRecordEvenIfArtworkStatusIsStale() {
                givenEligibleArtist();
                givenEligibleArtwork();
                when(salesCommitmentPort.hasActiveReservation(artworkId)).thenReturn(true);

                assertThatThrownBy(() -> auctionService.createAuction(request))
                                .isInstanceOf(DomainException.class).hasMessageContaining("active direct-sale reservation");
                verify(auctionRepository, never()).save(any());
        }

    @Test
    void cancelledArtworkCanBeResubmittedForReviewButSoldArtworkCannot() {
        givenEligibleArtist();
        givenEligibleArtwork();
        when(auctionRepository.existsByArtworkIdAndStatusIn(eq(artworkId), anyList())).thenReturn(false);
        when(auctionRepository.save(any(Auction.class))).thenAnswer(invocation -> invocation.getArgument(0));
        AuctionResponse response = auctionService.createAuction(request);

        assertThat(response.status()).isEqualTo(AuctionStatus.PENDING_REVIEW);
        verify(artworkStatusService).transitionAuctionParticipation(
                artworkId, com.artcenter.artwork.domain.AuctionParticipationStatus.PENDING_REVIEW,
                "Auction listing submitted for review.");

        when(artwork.getCommercialStatus()).thenReturn("Sold");
        assertThatThrownBy(() -> auctionService.createAuction(request))
                .isInstanceOf(DomainException.class).hasMessageContaining("not currently available");
    }

    @Test
    void approveAuction_shouldRejectNonAdmin() {
        UUID auctionId = UUID.randomUUID();
        AuthenticatedUserSummary user = mock(AuthenticatedUserSummary.class);

        when(currentUserPort.requireCurrentUser()).thenReturn(user);
        when(user.hasRole("ADMIN")).thenReturn(false);

        assertThatThrownBy(() -> auctionService.approveAuction(auctionId))
                .isInstanceOf(RuntimeException.class);

        verify(auctionRepository, never()).findByIdForUpdate(any());
        verify(auctionRepository, never()).save(any());
    }

    @Test
    void approveAuction_shouldReturnNotFoundWhenAuctionDoesNotExist() {
        UUID auctionId = UUID.randomUUID();
        AuthenticatedUserSummary admin = mock(AuthenticatedUserSummary.class);

        when(currentUserPort.requireCurrentUser()).thenReturn(admin);
        when(admin.hasRole("ADMIN")).thenReturn(true);
        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> auctionService.approveAuction(auctionId))
                .isInstanceOf(RuntimeException.class);

        verify(auctionRepository, never()).save(any());
    }

    @Test
    void approveAuction_shouldRejectAuctionAlreadyReviewed() {
        UUID auctionId = UUID.randomUUID();
        AuthenticatedUserSummary admin = mock(AuthenticatedUserSummary.class);

        Auction auction = createPendingAuction();
        auction.approve();

        when(currentUserPort.requireCurrentUser()).thenReturn(admin);
        when(admin.hasRole("ADMIN")).thenReturn(true);
        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        assertThatThrownBy(() -> auctionService.approveAuction(auctionId))
                .isInstanceOf(RuntimeException.class);

        verify(auctionRepository, never()).save(any());
    }


    @Test
    void updateAuctionPricing_shouldUpdatePricingSuccessfully() {
        UUID auctionId = UUID.randomUUID();

        givenEligibleArtist();

        Auction auction = createPendingAuction();

        when(auctionRepository.findByIdAndArtistId(auctionId, artistId))
                .thenReturn(Optional.of(auction));

        when(auctionRepository.save(any(Auction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UpdateAuctionPricingRequest updateRequest =
                createPricingUpdateRequest();

        AuctionResponse response = auctionService.updateAuctionPricing(
                auctionId,
                updateRequest
        );

        assertThat(response.startingPrice())
                .isEqualByComparingTo("120.00");
        assertThat(response.reservePrice())
                .isEqualByComparingTo("180.00");
        assertThat(response.buyNowPrice())
                .isEqualByComparingTo("250.00");
        assertThat(response.bidIncrement())
                .isEqualByComparingTo("10.00");

        verify(pricingValidator).validate(
                updateRequest.startingPrice(),
                updateRequest.reservePrice(),
                updateRequest.buyNowPrice(),
                updateRequest.bidIncrement()
        );

        verify(auctionRepository).save(auction);
    }

    @Test
    void updateAuctionPricing_shouldRejectNonArtist() {
        UUID auctionId = UUID.randomUUID();

        when(currentUserPort.requireCurrentUser()).thenReturn(artist);
        when(artist.hasRole("ARTIST")).thenReturn(false);

        assertThatThrownBy(() -> auctionService.updateAuctionPricing(
                auctionId,
                createPricingUpdateRequest()
        )).isInstanceOf(RuntimeException.class);

        verify(auctionRepository, never())
                .findByIdAndArtistId(any(), any());
        verify(auctionRepository, never()).save(any());
    }

    @Test
    void updateAuctionPricing_shouldRejectAuctionNotOwnedByArtist() {
        givenEligibleArtist();

        UUID auctionId = UUID.randomUUID();

        when(auctionRepository.findByIdAndArtistId(auctionId, artistId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> auctionService.updateAuctionPricing(
                auctionId,
                createPricingUpdateRequest()
        )).isInstanceOf(RuntimeException.class);

        verify(pricingValidator, never())
                .validate(any(), any(), any(), any());

        verify(auctionRepository, never()).save(any());
    }

    @Test
    void updateAuctionPricing_shouldRejectInvalidPricing() {
        givenEligibleArtist();

        UUID auctionId = UUID.randomUUID();
        Auction auction = createPendingAuction();

        when(auctionRepository.findByIdAndArtistId(auctionId, artistId))
                .thenReturn(Optional.of(auction));

        UpdateAuctionPricingRequest updateRequest =
                createPricingUpdateRequest();

        doThrow(new RuntimeException("Invalid auction pricing"))
                .when(pricingValidator)
                .validate(
                        updateRequest.startingPrice(),
                        updateRequest.reservePrice(),
                        updateRequest.buyNowPrice(),
                        updateRequest.bidIncrement()
                );

        assertThatThrownBy(() -> auctionService.updateAuctionPricing(
                auctionId,
                updateRequest
        )).hasMessageContaining("Invalid auction pricing");

        verify(auctionRepository, never()).save(any());
    }

    @Test
    void updateAuctionPricing_shouldRejectLockedAuction() {
        givenEligibleArtist();

        UUID auctionId = UUID.randomUUID();

        Auction auction = createPendingAuction();
        auction.approve();

        when(auctionRepository.findByIdAndArtistId(auctionId, artistId))
                .thenReturn(Optional.of(auction));

        assertThatThrownBy(() -> auctionService.updateAuctionPricing(
                auctionId,
                createPricingUpdateRequest()
        )).isInstanceOf(RuntimeException.class);

        verify(auctionRepository, never()).save(any());
    }

    @Test
    void listPublicAuctionsAndDetailRedactReservePriceForAnonymousCaller() {
        Auction active = createPendingAuction();
        active.approve();
        active.activate();
        when(currentUserPort.findCurrentUser()).thenReturn(Optional.empty());
        when(auctionRepository.findByStatusInOrderByStartsAtAsc(
                List.of(AuctionStatus.SCHEDULED, AuctionStatus.ACTIVE, AuctionStatus.PAUSED, AuctionStatus.CLOSED)
        )).thenReturn(List.of(active));
        when(auctionRepository.findById(active.getId())).thenReturn(Optional.of(active));
        when(artworkRepository.findById(artworkId)).thenReturn(Optional.of(artwork));
        when(artwork.getLifecycleState()).thenReturn(LifecycleState.PUBLISHED);
        when(artwork.getVisibility()).thenReturn(Visibility.PUBLIC);

        var list = auctionService.listPublicAuctions(null);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).reservePrice()).isNull();

        var detail = auctionService.getAuctionById(active.getId());
        assertThat(detail.reservePrice()).isNull();
        assertThat(detail.startingPrice()).isEqualByComparingTo("100.00");
    }

    @Test
    void restrictedArtworkAuctionIsHiddenFromAnonymousCallers() {
        Auction active = createPendingAuction();
        active.approve();
        active.activate();
        when(currentUserPort.findCurrentUser()).thenReturn(Optional.empty());
        when(auctionRepository.findByStatusInOrderByStartsAtAsc(
                List.of(AuctionStatus.SCHEDULED, AuctionStatus.ACTIVE, AuctionStatus.PAUSED, AuctionStatus.CLOSED)
        )).thenReturn(List.of(active));
        when(auctionRepository.findById(active.getId())).thenReturn(Optional.of(active));
        when(artworkRepository.findById(artworkId)).thenReturn(Optional.of(artwork));
        when(artwork.getLifecycleState()).thenReturn(LifecycleState.PUBLISHED);
        when(artwork.getVisibility()).thenReturn(Visibility.PUBLIC);
        when(artwork.isAdministrativelyRestricted()).thenReturn(true);

        assertThat(auctionService.listPublicAuctions(null)).isEmpty();
        assertThatThrownBy(() -> auctionService.getAuctionById(active.getId()))
                .isInstanceOf(DomainException.class)
                .satisfies(error -> assertThat(((DomainException) error).getCode()).isEqualTo("AUCTION_NOT_FOUND"));
    }

}
