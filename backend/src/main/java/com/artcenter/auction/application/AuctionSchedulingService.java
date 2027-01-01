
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.time.Duration;

@Service
public class AuctionSchedulingService {

    private static final Logger log =
            LoggerFactory.getLogger(AuctionSchedulingService.class);

    private static final String JOB_EXECUTION_ID_KEY = "jobExecutionId";

    private final AuctionRepository auctionRepository;
    private final AuctionOutcomeService auctionOutcomeService;
    private final ArtworkStatusService artworkStatusService;
    private final ApplicationEventPublisher eventPublisher;
    @Value("${artcenter.auction.notifications.closing-lead-times:PT24H,PT1H}")
    private String closingLeadTimes = "PT24H,PT1H";
    @Value("${artcenter.auction.scheduling.interval-ms:30000}")
    private long reminderCheckIntervalMillis = 30_000L;

    public AuctionSchedulingService(
            AuctionRepository auctionRepository,
            AuctionOutcomeService auctionOutcomeService,
            ArtworkStatusService artworkStatusService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.auctionRepository = auctionRepository;
        this.auctionOutcomeService = auctionOutcomeService;
        this.artworkStatusService = artworkStatusService;
        this.eventPublisher = eventPublisher;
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
                    AuctionLifecycleEvents.publish(eventPublisher, auction.getId(),
                            com.artcenter.communication.application.LifecycleNotificationType.AUCTION_SCHEDULED,
                            "scheduled", null, null);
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

            int closedCount = 0;

            for (Auction candidate : endedAuctions) {
                if (auctionOutcomeService.finalizeExpiredAuction(
                        candidate.getId(),
                        now
                )) {
                    artworkStatusService.transitionAuctionFromSchedule(
                            candidate.getArtworkId(),
                            AuctionParticipationStatus.CLOSED,
                            candidate.getArtistId(),
                            "Auction closed."
                    );
                    closedCount++;
                }
            }

            publishClosingReminders(now);

            long durationMs =
                    (System.nanoTime() - startTime) / 1_000_000;

            log.info(
                    "Auction scheduling job completed: scheduled={}, " +
                            "activatedFromApproved={}, activatedFromScheduled={}, " +
                            "closed={}, durationMs={}",
                    scheduledCount,
                    activatedApprovedCount,
                    activatedScheduledCount,
                    closedCount,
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
            AuctionLifecycleEvents.publish(eventPublisher, auction.getId(),
                    com.artcenter.communication.application.LifecycleNotificationType.AUCTION_OPENED,
                    "opened", null, null);
        }

        return dueAuctions.size();
    }

    private void publishClosingReminders(Instant now) {
        String configuredLeadTimes = closingLeadTimes == null || closingLeadTimes.isBlank()
                ? "PT24H,PT1H"
                : closingLeadTimes;
        for (String rawLeadTime : configuredLeadTimes.split(",")) {
            Duration leadTime = Duration.parse(rawLeadTime.trim());
            if (leadTime.isZero() || leadTime.isNegative()) {
                throw new IllegalStateException("Auction closing reminder lead times must be positive.");
            }
            Instant latestReminderTime = now.plus(leadTime);
            Instant earliestReminderTime = latestReminderTime.minusMillis(
                    Math.max(1L, reminderCheckIntervalMillis));
            for (Auction auction : auctionRepository.findByStatusAndEndsAtBetween(
                    AuctionStatus.ACTIVE, earliestReminderTime, latestReminderTime)) {
                long seconds = leadTime.getSeconds();
                AuctionLifecycleEvents.publish(eventPublisher, auction.getId(),
                        com.artcenter.communication.application.LifecycleNotificationType.AUCTION_CLOSING_SOON,
                        "closing:" + seconds, null, seconds);
                AuctionLifecycleEvents.publish(eventPublisher, auction.getId(),
                        com.artcenter.communication.application.LifecycleNotificationType.BID_SUBMISSION_DEADLINE,
                        "bid-deadline:" + seconds, null, seconds);
            }
        }
    }
}
