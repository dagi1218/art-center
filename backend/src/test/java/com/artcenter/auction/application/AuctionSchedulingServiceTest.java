
package com.artcenter.auction.application;

import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionStatus;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.artwork.application.ArtworkStatusService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.junit.jupiter.api.AfterEach;
import org.slf4j.MDC;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.Optional;


import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuctionSchedulingServiceTest {

    @Mock
    private AuctionRepository auctionRepository;

    @Mock
    private AuctionOutcomeService auctionOutcomeService;

    @Mock
    private ArtworkStatusService artworkStatusService;

    @InjectMocks
    private AuctionSchedulingService schedulingService;

    private Instant now;

    @BeforeEach
    void setUp() {
        now = Instant.now();
    }

    @AfterEach
    void clearMdc() {
        MDC.clear();
}

    private Auction createAuction(
            Instant startsAt,
            Instant endsAt
    ) {
        return Auction.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                new BigDecimal("100.00"),
                new BigDecimal("150.00"),
                new BigDecimal("200.00"),
                new BigDecimal("5.00"),
                startsAt,
                endsAt
        );
    }

    @Test
    void processAuctionSchedules_shouldScheduleApprovedFutureAuctions() {

        Auction auction = createAuction(
                now.plusSeconds(3600),
                now.plusSeconds(7200)
        );

        auction.approve();

        when(auctionRepository.findByIdForUpdate(auction.getId()))
                .thenReturn(Optional.of(auction));

        when(auctionRepository.findByStatusAndStartsAtAfter(
                eq(AuctionStatus.APPROVED),
                any(Instant.class)
        )).thenReturn(List.of(auction));

        when(auctionRepository.findByStatusAndStartsAtLessThanEqual(
                eq(AuctionStatus.APPROVED),
                any(Instant.class)
        )).thenReturn(List.of());

        when(auctionRepository.findByStatusAndStartsAtLessThanEqual(
                eq(AuctionStatus.SCHEDULED),
                any(Instant.class)
        )).thenReturn(List.of());

        when(auctionRepository.findByStatusAndEndsAtLessThanEqual(
                eq(AuctionStatus.ACTIVE),
                any(Instant.class)
        )).thenReturn(List.of());

        schedulingService.processAuctionSchedules();

        assertThat(auction.getStatus())
                .isEqualTo(AuctionStatus.SCHEDULED);
    }

    @Test
    void processAuctionSchedules_shouldActivateApprovedAuctionsWhenStartTimeArrives() {

        Auction auction = createAuction(
                now.minusSeconds(3600),
                now.plusSeconds(3600)
        );

        auction.approve();

        when(auctionRepository.findByIdForUpdate(auction.getId()))
                .thenReturn(Optional.of(auction));

        when(auctionRepository.findByStatusAndStartsAtAfter(
                eq(AuctionStatus.APPROVED),
                any(Instant.class)
        )).thenReturn(List.of());

        when(auctionRepository.findByStatusAndStartsAtLessThanEqual(
                eq(AuctionStatus.APPROVED),
                any(Instant.class)
        )).thenReturn(List.of(auction));

        when(auctionRepository.findByStatusAndStartsAtLessThanEqual(
                eq(AuctionStatus.SCHEDULED),
                any(Instant.class)
        )).thenReturn(List.of());

        when(auctionRepository.findByStatusAndEndsAtLessThanEqual(
                eq(AuctionStatus.ACTIVE),
                any(Instant.class)
        )).thenReturn(List.of());

        schedulingService.processAuctionSchedules();

        assertThat(auction.getStatus())
                .isEqualTo(AuctionStatus.ACTIVE);
    }

    @Test
    void processAuctionSchedules_shouldActivateScheduledAuctionsWhenStartTimeArrives() {

        Auction auction = createAuction(
                now.minusSeconds(3600),
                now.plusSeconds(3600)
        );

        auction.approve();
        auction.schedule();

        when(auctionRepository.findByIdForUpdate(auction.getId()))
                .thenReturn(Optional.of(auction));

        when(auctionRepository.findByStatusAndStartsAtAfter(
                eq(AuctionStatus.APPROVED),
                any(Instant.class)
        )).thenReturn(List.of());

        when(auctionRepository.findByStatusAndStartsAtLessThanEqual(
                eq(AuctionStatus.APPROVED),
                any(Instant.class)
        )).thenReturn(List.of());

        when(auctionRepository.findByStatusAndStartsAtLessThanEqual(
                eq(AuctionStatus.SCHEDULED),
                any(Instant.class)
        )).thenReturn(List.of(auction));

        when(auctionRepository.findByStatusAndEndsAtLessThanEqual(
                eq(AuctionStatus.ACTIVE),
                any(Instant.class)
        )).thenReturn(List.of());

        schedulingService.processAuctionSchedules();

        assertThat(auction.getStatus())
                .isEqualTo(AuctionStatus.ACTIVE);
    }

    @Test
    void processAuctionSchedules_shouldCloseActiveAuctionsWhenEndTimeArrives() {

        Auction auction = createAuction(
                now.minusSeconds(7200),
                now.minusSeconds(3600)
        );

        auction.approve();
        auction.activate();

        when(auctionRepository.findByStatusAndStartsAtAfter(
                eq(AuctionStatus.APPROVED),
                any(Instant.class)
        )).thenReturn(List.of());

        when(auctionRepository.findByStatusAndStartsAtLessThanEqual(
                eq(AuctionStatus.APPROVED),
                any(Instant.class)
        )).thenReturn(List.of());

        when(auctionRepository.findByStatusAndStartsAtLessThanEqual(
                eq(AuctionStatus.SCHEDULED),
                any(Instant.class)
        )).thenReturn(List.of());

        when(auctionRepository.findByStatusAndEndsAtLessThanEqual(
                eq(AuctionStatus.ACTIVE),
                any(Instant.class)
        )).thenReturn(List.of(auction));

        when(auctionOutcomeService.finalizeExpiredAuction(
                eq(auction.getId()),
                any(Instant.class)
        )).thenReturn(true);

        schedulingService.processAuctionSchedules();

        verify(auctionOutcomeService).finalizeExpiredAuction(
                eq(auction.getId()),
                any(Instant.class)
        );
    }

    @Test
    void processAuctionSchedules_shouldLeaveNotDueAuctionsUnchanged() {

        Auction auction = createAuction(
                now.plusSeconds(3600),
                now.plusSeconds(7200)
        );

        auction.approve();

        when(auctionRepository.findByStatusAndStartsAtAfter(
                eq(AuctionStatus.APPROVED),
                any(Instant.class)
        )).thenReturn(List.of());

        when(auctionRepository.findByStatusAndStartsAtLessThanEqual(
                eq(AuctionStatus.APPROVED),
                any(Instant.class)
        )).thenReturn(List.of());

        when(auctionRepository.findByStatusAndStartsAtLessThanEqual(
                eq(AuctionStatus.SCHEDULED),
                any(Instant.class)
        )).thenReturn(List.of());

        when(auctionRepository.findByStatusAndEndsAtLessThanEqual(
                eq(AuctionStatus.ACTIVE),
                any(Instant.class)
        )).thenReturn(List.of());

        schedulingService.processAuctionSchedules();

        assertThat(auction.getStatus())
                .isEqualTo(AuctionStatus.APPROVED);
    }

    @Test
    void processAuctionSchedules_shouldClearJobExecutionIdAfterSuccess() {

        stubEmptyRepositoryResults();

        schedulingService.processAuctionSchedules();

        assertThat(MDC.get("jobExecutionId")).isNull();
}
    @Test
    void processAuctionSchedules_shouldPropagateRepositoryFailure() {

        when(auctionRepository.findByStatusAndStartsAtAfter(
                eq(AuctionStatus.APPROVED),
                any(Instant.class)
        )).thenThrow(new RuntimeException("Database unavailable"));

        assertThrows(
                RuntimeException.class,
                () -> schedulingService.processAuctionSchedules()
        );

        assertThat(MDC.get("jobExecutionId")).isNull();
        }
        
    @Test
    void processAuctionSchedules_shouldCompleteWhenNoAuctionsAreDue() {

        stubEmptyRepositoryResults();

        org.assertj.core.api.Assertions.assertThatCode(
                () -> schedulingService.processAuctionSchedules()
        ).doesNotThrowAnyException();

        verify(auctionRepository, times(2))
                .findByStatusAndStartsAtLessThanEqual(
                        any(AuctionStatus.class),
                        any(Instant.class)
                );
        }

        private void stubEmptyRepositoryResults() {

        when(auctionRepository.findByStatusAndStartsAtAfter(
                eq(AuctionStatus.APPROVED),
                any(Instant.class)
        )).thenReturn(List.of());

        when(auctionRepository.findByStatusAndStartsAtLessThanEqual(
                any(AuctionStatus.class),
                any(Instant.class)
        )).thenReturn(List.of());

        when(auctionRepository.findByStatusAndEndsAtLessThanEqual(
                eq(AuctionStatus.ACTIVE),
                any(Instant.class)
        )).thenReturn(List.of());
        }
}
