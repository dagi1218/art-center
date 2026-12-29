package com.artcenter.auction.application;

import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.artwork.application.ArtworkStatusService;
import com.artcenter.artwork.domain.AuctionParticipationStatus;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.AuctionModerationPort;
import com.artcenter.communication.application.PlatformNotificationEvent;
import com.artcenter.communication.domain.NotificationCategory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class AuctionModerationService implements AuctionModerationPort {

    private final AuctionRepository auctionRepository;
    private final ApplicationEventPublisher eventPublisher;
        private final ArtworkStatusService artworkStatusService;

    public AuctionModerationService(
            AuctionRepository auctionRepository,
                        ApplicationEventPublisher eventPublisher,
                        ArtworkStatusService artworkStatusService
    ) {
        this.auctionRepository = auctionRepository;
        this.eventPublisher = eventPublisher;
                this.artworkStatusService = artworkStatusService;
    }

    @Override
    @Transactional
    public void cancelAuction(UUID auctionId, UUID reportId) {
        Auction auction = auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "AUCTION_NOT_FOUND",
                        "The reported auction could not be found."
                ));

        var artworkStatus = artworkStatusService.cancelAuctionForModeration(
                auction.getArtworkId(),
                auction.getArtistId(),
                "Auction cancelled following moderation review. Report " + reportId + "."
        );
        auction.cancelForModeration("Cancelled following moderation review. Report " + reportId + ".",
                Instant.now(), artworkStatus);
        auctionRepository.save(auction);

        eventPublisher.publishEvent(new PlatformNotificationEvent(
                NotificationCategory.MODERATION,
                auction.getArtistId(),
                "Auction cancelled after moderation review",
                "One of your auctions was cancelled following a review of a community-guidelines report.",
                "MODERATION_ACTION",
                reportId.toString(),
                Instant.now()
        ));
    }

        @Override
        @Transactional
        public void restoreAuctionAfterAppeal(UUID auctionId, UUID enforcementId, UUID reviewerId) {
                Auction auction = auctionRepository.findByIdForUpdate(auctionId)
                                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "AUCTION_NOT_FOUND",
                                                "The appealed auction could not be found."));
                AuctionParticipationStatus previousArtworkStatus = auction.getModerationArtworkStatusBeforeCancellation();
                auction.restoreAfterModerationAppeal();
                artworkStatusService.restoreAuctionAfterModerationAppeal(
                                auction.getArtworkId(), previousArtworkStatus, auction.getArtistId(),
                                "Auction cancellation overturned by appeal " + enforcementId + " by reviewer " + reviewerId + ".");
                auctionRepository.save(auction);
                eventPublisher.publishEvent(new PlatformNotificationEvent(
                                NotificationCategory.MODERATION,
                                auction.getArtistId(),
                                "Auction cancellation overturned",
                                "An appeal was approved and your auction has been restored to its prior status.",
                                "MODERATION_APPEAL_OVERTURNED",
                                enforcementId.toString(),
                                Instant.now()
                ));
        }
}