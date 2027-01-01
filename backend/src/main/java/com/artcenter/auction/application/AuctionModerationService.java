package com.artcenter.auction.application;

import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.infrastructure.AuctionRepository;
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

    public AuctionModerationService(
            AuctionRepository auctionRepository,
            ApplicationEventPublisher eventPublisher
    ) {
        this.auctionRepository = auctionRepository;
        this.eventPublisher = eventPublisher;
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

        auction.cancelForModeration();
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
}