package com.artcenter.auction.application;

import com.artcenter.auction.api.AuctionFailureReportRequest;
import com.artcenter.auction.api.AuctionOfferResponse;
import com.artcenter.auction.api.AuctionPaymentReportRequest;
import com.artcenter.auction.api.RespondToAuctionOfferRequest;
import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionOfferStatus;
import com.artcenter.auction.domain.AuctionSaleOffer;
import com.artcenter.auction.domain.AuctionStatus;
import com.artcenter.auction.domain.Bid;
import com.artcenter.auction.domain.BidStatus;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.auction.infrastructure.AuctionSaleOfferRepository;
import com.artcenter.auction.infrastructure.BidRepository;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.communication.application.PlatformNotificationEvent;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AuctionOutcomeService {

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final AuctionSaleOfferRepository offerRepository;
    private final ArtworkRepository artworkRepository;
    private final CurrentUserPort currentUserPort;
    private final ApplicationEventPublisher eventPublisher;
    private final Duration responseDeadline;
    private final Duration paymentReportDeadline;

    public AuctionOutcomeService(
            AuctionRepository auctionRepository,
            BidRepository bidRepository,
            AuctionSaleOfferRepository offerRepository,
            ArtworkRepository artworkRepository,
            CurrentUserPort currentUserPort,
            ApplicationEventPublisher eventPublisher,
            @Value("${artcenter.auction.winner-response-deadline-hours:48}") long responseDeadlineHours,
            @Value("${artcenter.auction.payment-report-deadline-hours:72}") long paymentReportDeadlineHours
    ) {
        if (responseDeadlineHours < 1 || paymentReportDeadlineHours < 1) {
            throw new IllegalArgumentException("Auction response deadlines must be at least one hour.");
        }
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.offerRepository = offerRepository;
        this.artworkRepository = artworkRepository;
        this.currentUserPort = currentUserPort;
        this.eventPublisher = eventPublisher;
        this.responseDeadline = Duration.ofHours(responseDeadlineHours);
        this.paymentReportDeadline = Duration.ofHours(paymentReportDeadlineHours);
    }

    @Transactional
    public boolean finalizeExpiredAuction(UUID auctionId, Instant now) {
        Auction auction = auctionRepository.findByIdForUpdate(auctionId).orElse(null);
        if (auction == null
                || auction.getStatus() != AuctionStatus.ACTIVE
                || auction.getEndsAt().isAfter(now)) {
            return false;
        }

        artworkRepository.findByIdForUpdate(auction.getArtworkId())
            .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND,
                "ARTWORK_NOT_FOUND", "The artwork associated with this auction could not be found."));

        Bid highestBid = bidRepository
                .findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                        auctionId,
                        BidStatus.ACTIVE
                )
                .orElse(null);

        if (highestBid == null || (auction.getReservePrice() != null
                && highestBid.getAmount().compareTo(auction.getReservePrice()) < 0)) {
            auction.closeWithoutWinner(now);
            return true;
        }

        auction.closeWithWinningBid(
                highestBid.getBidderId(),
                highestBid.getId(),
                highestBid.getAmount(),
                now
        );
        startWinningOffer(auction, now);
        return true;
    }

    @Transactional
    public List<AuctionOfferResponse> getOffers(UUID auctionId) {
        Auction auction = findAuction(auctionId);
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        if (!auction.getArtistId().equals(user.id())
                && offerRepository.findAllByAuctionIdOrderByCreatedAtAscIdAsc(auctionId).stream()
                .noneMatch(offer -> offer.getBidderId().equals(user.id()))) {
            throw forbidden("AUCTION_OFFERS_FORBIDDEN", "Only the artist and offered bidders can view these offers.");
        }
        return offerRepository.findAllByAuctionIdOrderByCreatedAtAscIdAsc(auctionId).stream()
                .filter(offer -> auction.getArtistId().equals(user.id()) || offer.getBidderId().equals(user.id()))
                .map(AuctionOfferResponse::from)
                .toList();
    }

    @Transactional
    public AuctionOfferResponse respond(UUID auctionId, UUID offerId, RespondToAuctionOfferRequest request) {
        AuctionSaleOffer offer = findAuthorizedOffer(auctionId, offerId, false);
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        requireRole(user, "BUYER", "Only an active buyer can respond to a winning offer.");
        Instant now = Instant.now();

        if (request.decision() == RespondToAuctionOfferRequest.Decision.ACCEPT) {
            offer.accept(now, now.plus(paymentReportDeadline));
            publish(offer.getBidderId(), "AUCTION_OFFER_ACCEPTED", offer.getId(),
                    "Auction offer accepted", "Your acceptance is recorded. Report your transaction payment by the deadline; ArtCenter does not process payments.");
            publish(auctionArtistId(auctionId), "AUCTION_OFFER_ACCEPTED", offer.getId(),
                    "Winning bidder accepted", "The winning bidder accepted the offer and has a payment-reporting deadline.");
        } else {
            offer.decline(now);
            publish(auctionArtistId(auctionId), "AUCTION_OFFER_DECLINED", offer.getId(),
                    "Winning bidder declined", "The bidder declined the offer. The next reserve-qualified bidder will be offered the artwork, if available.");
            offerNextEligibleBid(findAuction(auctionId), now);
        }
        return AuctionOfferResponse.from(offer);
    }

    @Transactional
    public AuctionOfferResponse reportPayment(
            UUID auctionId,
            UUID offerId,
            AuctionPaymentReportRequest request
    ) {
        AuctionSaleOffer offer = findAuthorizedOffer(auctionId, offerId, false);
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        requireRole(user, "BUYER", "Only an active buyer can report their payment status.");
        boolean paid = request.status() == AuctionPaymentReportRequest.PaymentStatus.PAID;
        offer.reportPayment(paid, Instant.now());
        publish(auctionArtistId(auctionId), "AUCTION_PAYMENT_REPORTED", offer.getId(),
                "Bidder reported payment status", "The bidder self-reported " + (paid ? "payment made" : "payment not made")
                        + ". This is not independently verified and ArtCenter does not process payments.");
        return AuctionOfferResponse.from(offer);
    }

    @Transactional
    public AuctionOfferResponse reportFailure(
            UUID auctionId,
            UUID offerId,
            AuctionFailureReportRequest request
    ) {
        AuctionSaleOffer offer = findAuthorizedOffer(auctionId, offerId, true);
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        requireRole(user, "ARTIST", "Only an active artist can report a failed winning transaction.");
        offer.reportOutcome(request.toStatus(), request.reason().trim());
        publish(offer.getBidderId(), "AUCTION_TRANSACTION_" + request.outcome(), offer.getId(),
                "Auction transaction " + request.outcome().name().toLowerCase(),
                "The artist reported the winning transaction as " + request.outcome().name().toLowerCase()
                        + ": " + request.reason().trim());
        publish(user.id(), "AUCTION_TRANSACTION_" + request.outcome(), offer.getId(),
                "Auction transaction outcome recorded", "Your transaction outcome report has been recorded.");
        offerNextEligibleBid(findAuction(auctionId), Instant.now());
        return AuctionOfferResponse.from(offer);
    }

    /** Called when an auction closes; the winning offer captures the configured deadline. */
    @Transactional
    public void startWinningOffer(Auction auction, Instant now) {
        if (auction.getStatus() != AuctionStatus.CLOSED
                || auction.getOutcome() != com.artcenter.auction.domain.AuctionOutcome.BID_WON) {
            return;
        }
        offerNextEligibleBid(auction, now);
    }

    /** Called by the auction scheduler to flag expiries and notify both parties. */
    @Transactional
    public void processDeadlines(Instant now) {
        List<AuctionSaleOffer> responseDue = offerRepository.findAllByStatusAndResponseDeadlineAtLessThanEqual(
                AuctionOfferStatus.PENDING_RESPONSE, now);
        for (AuctionSaleOffer candidate : responseDue) {
            processResponseExpiry(candidate.getAuctionId(), candidate.getId(), now);
        }

        List<AuctionSaleOffer> paymentDue = offerRepository.findAllByStatusAndPaymentReportDeadlineAtLessThanEqual(
                AuctionOfferStatus.AWAITING_PAYMENT_REPORT, now);
        for (AuctionSaleOffer candidate : paymentDue) {
            Auction auction = lockAuction(candidate.getAuctionId());
            AuctionSaleOffer offer = offerRepository.findById(candidate.getId()).orElse(null);
            if (offer != null && offer.getStatus() == AuctionOfferStatus.AWAITING_PAYMENT_REPORT
                    && offer.getPaymentReportDeadlineAt() != null
                    && !offer.getPaymentReportDeadlineAt().isAfter(now)) {
                offer.missPaymentReportDeadline();
                notifyDeadlineMissed(auction, offer, "payment-reporting");
            }
        }
    }

    private void processResponseExpiry(UUID auctionId, UUID offerId, Instant now) {
        Auction auction = lockAuction(auctionId);
        AuctionSaleOffer offer = offerRepository.findById(offerId).orElse(null);
        if (offer == null || offer.getStatus() != AuctionOfferStatus.PENDING_RESPONSE
                || offer.getResponseDeadlineAt().isAfter(now)) {
            return;
        }
        offer.missResponseDeadline();
        notifyDeadlineMissed(auction, offer, "response");
        offerNextEligibleBid(auction, now);
    }

    private void notifyDeadlineMissed(Auction auction, AuctionSaleOffer offer, String deadlineType) {
        String title = "Auction " + deadlineType + " deadline missed";
        String body = deadlineType.equals("response")
                ? "You did not respond before the winning-offer deadline. The offer has expired."
                : "The bidder did not report payment before the deadline. Contact the bidder or report the transaction outcome.";
        publish(offer.getBidderId(), "AUCTION_" + deadlineType.toUpperCase() + "_DEADLINE_MISSED", offer.getId(), title, body);
        publish(auction.getArtistId(), "AUCTION_" + deadlineType.toUpperCase() + "_DEADLINE_MISSED", offer.getId(), title,
                deadlineType.equals("response")
                        ? "The winning bidder missed the response deadline; the next reserve-qualified bidder will be offered the artwork, if available."
                        : "The bidder missed the payment-reporting deadline. The status is flagged; report a failed or cancelled transaction to continue the fallback process.");
    }

    private void offerNextEligibleBid(Auction auction, Instant now) {
        artworkRepository.findByIdForUpdate(auction.getArtworkId())
            .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND,
                "ARTWORK_NOT_FOUND", "The artwork associated with this auction could not be found."));
        Set<UUID> alreadyOfferedBidders = new HashSet<>();
        for (AuctionSaleOffer previous : offerRepository.findAllByAuctionIdOrderByCreatedAtAscIdAsc(auction.getId())) {
            alreadyOfferedBidders.add(previous.getBidderId());
        }

        List<Bid> rankedBids = new ArrayList<>(bidRepository.findAllByAuctionIdOrderByCreatedAtDescIdDesc(auction.getId()));
        rankedBids.removeIf(bid -> bid.getStatus() != BidStatus.ACTIVE);
        rankedBids.sort(Comparator.comparing(Bid::getAmount).reversed()
            .thenComparing(Bid::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Bid::getId));

        for (Bid bid : rankedBids) {
            if (auction.getReservePrice() != null && bid.getAmount().compareTo(auction.getReservePrice()) < 0) {
                break;
            }
            if (alreadyOfferedBidders.contains(bid.getBidderId())) {
                continue;
            }
            AuctionSaleOffer offer = offerRepository.save(AuctionSaleOffer.create(bid, now.plus(responseDeadline)));
            publish(bid.getBidderId(), "AUCTION_WINNING_OFFER", offer.getId(),
                    "You have a winning auction offer", "You have " + responseDeadline.toHours()
                            + " hours to accept or decline this offer. If accepted, report your payment status by the separately stated deadline. ArtCenter does not process payments.");
            publish(auction.getArtistId(), "AUCTION_WINNING_OFFER", offer.getId(),
                    "Winning offer sent", "A winning offer was sent to the next reserve-qualified bidder. Their response deadline is "
                            + offer.getResponseDeadlineAt() + ".");
            return;
        }
    }

    private AuctionSaleOffer findAuthorizedOffer(UUID auctionId, UUID offerId, boolean artistAction) {
        Auction auction = lockAuction(auctionId);
        AuctionSaleOffer offer = offerRepository.findById(offerId)
                .filter(candidate -> candidate.getAuctionId().equals(auctionId))
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "AUCTION_OFFER_NOT_FOUND", "Auction offer not found."));
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        boolean authorized = artistAction
                ? auction.getArtistId().equals(user.id())
                : offer.getBidderId().equals(user.id());
        if (!authorized) {
            throw forbidden("AUCTION_OFFER_ACTION_FORBIDDEN", "You are not authorized to act on this offer.");
        }
        return offer;
    }

    private Auction lockAuction(UUID auctionId) {
        return auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "AUCTION_NOT_FOUND", "Auction not found."));
    }

    private Auction findAuction(UUID auctionId) {
        return auctionRepository.findById(auctionId)
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "AUCTION_NOT_FOUND", "Auction not found."));
    }

    private UUID auctionArtistId(UUID auctionId) {
        return findAuction(auctionId).getArtistId();
    }

    private void requireRole(AuthenticatedUserSummary user, String role, String message) {
        if (!user.hasRole(role)) {
            throw forbidden("AUCTION_ROLE_REQUIRED", message);
        }
    }

    private DomainException forbidden(String code, String message) {
        return new DomainException(HttpStatus.FORBIDDEN, code, message);
    }

    private void publish(UUID recipientId, String eventType, UUID offerId, String title, String body) {
        eventPublisher.publishEvent(new PlatformNotificationEvent(
                NotificationCategory.AUCTIONS,
                recipientId,
                title,
                body,
                eventType,
                offerId.toString() + ":" + eventType,
                Instant.now()
        ));
    }
}