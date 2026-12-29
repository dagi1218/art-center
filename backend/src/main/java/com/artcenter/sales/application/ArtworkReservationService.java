package com.artcenter.sales.application;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.sales.api.*;
import com.artcenter.sales.domain.ArtworkReservation;
import com.artcenter.sales.domain.PurchaseAgreement;
import com.artcenter.sales.infrastructure.ArtworkReservationRepository;
import com.artcenter.sales.infrastructure.PurchaseAgreementRepository;
import com.artcenter.sales.infrastructure.CommercialTransactionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
@Transactional
public class ArtworkReservationService implements SalesCommitmentPort {
    private final ArtworkRepository artworks;
    private final ArtworkReservationRepository reservations;
    private final PurchaseAgreementRepository agreements;
    private final AuctionRepository auctions;
    private final com.artcenter.auction.infrastructure.AuctionSaleOfferRepository auctionOffers;
    private final CommercialTransactionRepository transactions;
    private final CurrentUserPort users;

    public ArtworkReservationService(ArtworkRepository artworks, ArtworkReservationRepository reservations,
            PurchaseAgreementRepository agreements, AuctionRepository auctions,
            com.artcenter.auction.infrastructure.AuctionSaleOfferRepository auctionOffers,
            CommercialTransactionRepository transactions,
            CurrentUserPort users) {
        this.artworks = artworks; this.reservations = reservations; this.agreements = agreements;
        this.auctions = auctions; this.auctionOffers = auctionOffers; this.transactions = transactions; this.users = users;
    }

    public ArtworkReservationResponse reserve(UUID artworkId, ReserveArtworkRequest request) {
        AuthenticatedUserSummary actor = users.requireCurrentUser();
        Artwork artwork = lockArtwork(artworkId);
        requireArtistOwner(actor, artwork);
        requireAvailable(artwork);
        ArtworkReservation saved = createReservation(artwork, request.buyerId(), actor.id(), request.reason());
        artwork.reserveForSale();
        return ArtworkReservationResponse.from(saved);
    }

    public PurchaseAgreementResponse recordAgreement(RecordPurchaseAgreementRequest request) {
        AuthenticatedUserSummary actor = users.requireCurrentUser();
        Artwork artwork = lockArtwork(request.artworkId());
        requireArtistOwner(actor, artwork);
        if (artwork.getLifecycleState() != LifecycleState.PUBLISHED) {
            throw conflict("ARTWORK_NOT_PUBLISHED", "A purchase agreement can only be recorded for a published artwork.");
        }
        ArtworkReservation reservation = reservations.findByArtworkIdAndStatus(artwork.getId(), "ACTIVE").orElse(null);
        if (reservation == null) {
            requireAvailable(artwork);
            reservation = createReservation(artwork, request.buyerId(), actor.id(), "Purchase agreement recorded");
            artwork.reserveForSale();
        } else if (!reservation.getBuyerId().equals(request.buyerId())) {
            throw conflict("ARTWORK_COMMITMENT_CONFLICT", "This artwork is already reserved for another buyer.");
        }
        if (agreements.existsByReservationId(reservation.getId()))
            throw conflict("PURCHASE_AGREEMENT_ALREADY_RECORDED", "A purchase agreement has already been recorded for this reservation.");
        PurchaseAgreement agreement = agreements.save(PurchaseAgreement.create(UUID.randomUUID(), reservation.getId(),
                request.buyerId(), artwork.getId(), actor.id(), request.terms().trim()));
        return PurchaseAgreementResponse.from(agreement);
    }

    public ArtworkReservationResponse release(UUID reservationId, ReleaseReservationRequest request) {
        AuthenticatedUserSummary actor = users.requireCurrentUser();
        ArtworkReservation reservation = reservations.findById(reservationId).orElseThrow(() ->
                new DomainException(HttpStatus.NOT_FOUND, "RESERVATION_NOT_FOUND", "Reservation was not found."));
        Artwork artwork = lockArtwork(reservation.getArtworkId());
        if (!reservation.getStatus().equals("ACTIVE")) throw conflict("RESERVATION_NOT_ACTIVE", "This reservation is already closed.");
        if (transactions.existsByArtworkIdAndStatus(reservation.getArtworkId(),
                com.artcenter.sales.domain.CommercialTransaction.Status.AWAITING_CONFIRMATION)) {
            throw conflict("DIRECT_SALE_TRANSACTION_ACTIVE", "An active direct-sale transaction must be completed before releasing this reservation.");
        }
        if (!actor.id().equals(artwork.getArtistId()) && !actor.id().equals(reservation.getBuyerId())) {
            throw new DomainException(HttpStatus.FORBIDDEN, "RESERVATION_PARTICIPANT_REQUIRED", "Only the artist or identified buyer can close this reservation.");
        }
        boolean sold = "COMPLETED".equals(request.outcome());
        reservation.release(request.outcome() + ": " + request.reason().trim(), sold);
        if (sold) artwork.markSold(); else artwork.releaseSaleReservation();
        return ArtworkReservationResponse.from(reservation);
    }

    private ArtworkReservation createReservation(Artwork artwork, UUID buyerId, UUID actorId, String reason) {
        if (buyerId.equals(artwork.getArtistId()))
            throw new DomainException(HttpStatus.BAD_REQUEST, "RESERVATION_SELF_BUYER", "The artwork's artist cannot be its buyer.");
        return reservations.save(ArtworkReservation.create(UUID.randomUUID(), artwork.getId(), buyerId, actorId, reason.trim()));
    }
    private Artwork lockArtwork(UUID id) {
        return artworks.findByIdForUpdate(id).orElseThrow(() ->
                new DomainException(HttpStatus.NOT_FOUND, "ARTWORK_NOT_FOUND", "The requested artwork was not found."));
    }
    private void requireArtistOwner(AuthenticatedUserSummary actor, Artwork artwork) {
        if (!actor.hasRole("ARTIST") || !actor.id().equals(artwork.getArtistId()))
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTIST_OWNERSHIP_REQUIRED", "Only the artwork's artist can manage its sale reservation.");
    }
    private void requireAvailable(Artwork artwork) {
        if (!"Available".equals(artwork.getCommercialStatus())) throw conflict("ARTWORK_NOT_AVAILABLE", "The artwork is not currently available for direct sale.");
        if (hasActiveReservation(artwork.getId()))
            throw conflict("ARTWORK_RESERVED", "The artwork already has an active direct-sale reservation.");
        if (auctions.existsByArtworkIdAndStatusIn(artwork.getId(), java.util.List.of(
                com.artcenter.auction.domain.AuctionStatus.PENDING_REVIEW, com.artcenter.auction.domain.AuctionStatus.APPROVED,
                com.artcenter.auction.domain.AuctionStatus.SCHEDULED, com.artcenter.auction.domain.AuctionStatus.ACTIVE)))
            throw conflict("ARTWORK_AUCTION_COMMITMENT", "The artwork has an active auction commitment.");
        if (auctionOffers.existsCommitmentForArtwork(artwork.getId(), java.util.List.of(
                com.artcenter.auction.domain.AuctionOfferStatus.PENDING_RESPONSE,
                com.artcenter.auction.domain.AuctionOfferStatus.AWAITING_PAYMENT_REPORT,
                com.artcenter.auction.domain.AuctionOfferStatus.PAYMENT_REPORTED,
                com.artcenter.auction.domain.AuctionOfferStatus.PAYMENT_DEADLINE_MISSED)))
            throw conflict("ARTWORK_AUCTION_WINNER_COMMITMENT", "The artwork has an unresolved auction winner commitment.");
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasActiveReservation(UUID artworkId) {
        return reservations.findByArtworkIdAndStatus(artworkId, "ACTIVE").isPresent();
    }
    private DomainException conflict(String code, String message) { return new DomainException(HttpStatus.CONFLICT, code, message); }
}
