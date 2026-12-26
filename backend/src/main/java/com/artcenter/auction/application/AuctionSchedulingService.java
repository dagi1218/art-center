
package com.artcenter.auction.application;

import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionStatus;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.artwork.application.ArtworkStatusService;
import com.artcenter.artwork.domain.AuctionParticipationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AuctionSchedulingService {

    private static final Logger log =
            LoggerFactory.getLogger(AuctionSchedulingService.class);

    private static final String JOB_EXECUTION_ID_KEY = "jobExecutionId";

    private final AuctionRepository auctionRepository;
    private final ArtworkStatusService artworkStatusService;

    public AuctionSchedulingService(AuctionRepository auctionRepository, ArtworkStatusService artworkStatusService) {
        this.auctionRepository = auctionRepository;
        this.artworkStatusService = artworkStatusService;
    }

    @Scheduled(
            fixedDelayString =
                    "${artcenter.auction.scheduling.interval-ms:30000}"
    )
    @Transactional
    public void processAuctionSchedules() {

        String jobExecutionId = UUID.randomUUID().toString();
        long startTime = System.nanoTime();

        MDC.put(JOB_EXECUTION_ID_KEY, jobExecutionId);

        try {
            Instant now = Instant.now();

            log.info("Auction scheduling job started");

            // 1. Mark approved auctions with future start times as scheduled.
            List<Auction> approvedFutureAuctions =
                    auctionRepository.findByStatusAndStartsAtAfter(
                            AuctionStatus.APPROVED,
                            now
                    );

            for (Auction auction : approvedFutureAuctions) {
                auction.schedule();
                artworkStatusService.transitionAuctionFromSchedule(auction.getArtworkId(), AuctionParticipationStatus.SCHEDULED,
                        auction.getArtistId(), "Auction scheduled.");
            }

            int scheduledCount = approvedFutureAuctions.size();

            // 2. Activate approved auctions whose start time has arrived.
            int activatedApprovedCount =
                    activateDueAuctions(AuctionStatus.APPROVED, now);

            // 3. Activate scheduled auctions whose start time has arrived.
            int activatedScheduledCount =
                    activateDueAuctions(AuctionStatus.SCHEDULED, now);

            // 4. Close active auctions whose end time has arrived.
            List<Auction> endedAuctions =
                    auctionRepository.findByStatusAndEndsAtLessThanEqual(
                            AuctionStatus.ACTIVE,
                            now
                    );

            for (Auction candidate : endedAuctions) {
                auctionRepository.findByIdForUpdate(candidate.getId())
                        .filter(auction -> auction.getStatus() == AuctionStatus.ACTIVE)
                        .filter(auction -> !auction.getEndsAt().isAfter(now))
                        .ifPresent(auction -> {
                            auction.close();
                            artworkStatusService.transitionAuctionFromSchedule(auction.getArtworkId(), AuctionParticipationStatus.CLOSED,
                                    auction.getArtistId(), "Auction closed.");
                        });
            }

            long durationMs =
                    (System.nanoTime() - startTime) / 1_000_000;

            log.info(
                    "Auction scheduling job completed: scheduled={}, " +
                            "activatedFromApproved={}, activatedFromScheduled={}, " +
                            "closed={}, durationMs={}",
                    scheduledCount,
                    activatedApprovedCount,
                    activatedScheduledCount,
                    endedAuctions.size(),
                    durationMs
            );

        } catch (RuntimeException ex) {
            log.error(
                    "Auction scheduling job failed: exceptionType={}",
                    ex.getClass().getSimpleName()
            );

            throw ex;

        } finally {
            MDC.remove(JOB_EXECUTION_ID_KEY);
        }
    }

    private int activateDueAuctions(
            AuctionStatus status,
            Instant now
    ) {
        List<Auction> dueAuctions =
                auctionRepository.findByStatusAndStartsAtLessThanEqual(
                        status,
                        now
                );

        for (Auction auction : dueAuctions) {
            auction.activate();
            artworkStatusService.transitionAuctionFromSchedule(auction.getArtworkId(), AuctionParticipationStatus.ACTIVE,
                    auction.getArtistId(), "Auction activated.");
        }

        return dueAuctions.size();
    }
}
