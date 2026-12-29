package com.artcenter.sales.application;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.sales.api.*;
import com.artcenter.sales.domain.*;
import com.artcenter.sales.infrastructure.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.UUID;

@Service @Transactional
public class CommercialTransactionService {
    private final CommercialTransactionRepository transactions;
    private final PurchaseAgreementRepository agreements;
    private final CommissionRequestRepository commissions;
    private final ArtworkRepository artworks;
    private final ArtworkReservationRepository reservations;
    private final CurrentUserPort users;
    public CommercialTransactionService(CommercialTransactionRepository transactions, PurchaseAgreementRepository agreements,
            CommissionRequestRepository commissions, ArtworkRepository artworks,
            ArtworkReservationRepository reservations, CurrentUserPort users) {
        this.transactions=transactions; this.agreements=agreements; this.commissions=commissions;
        this.artworks=artworks; this.reservations=reservations; this.users=users;
    }
    public CommercialTransactionResponse create(CreateCommercialTransactionRequest request) {
        UUID actor=users.requireCurrentUser().id();
        CommercialTransaction.SourceType type=CommercialTransaction.SourceType.valueOf(request.sourceType().name());
        var existing=transactions.findBySourceTypeAndSourceId(type,request.sourceId());
        if(existing.isPresent()) { requireParticipant(existing.get(),actor); return CommercialTransactionResponse.from(existing.get()); }
        UUID buyer, artist, artworkId=null, commissionId=null; String terms;
        if(type==CommercialTransaction.SourceType.DIRECT_SALE) {
            PurchaseAgreement a=agreements.findById(request.sourceId()).orElseThrow(()->notFound("PURCHASE_AGREEMENT_NOT_FOUND","A recorded purchase agreement is required."));
            Artwork artwork=artworks.findByIdForUpdate(a.getArtworkId()).orElseThrow(()->notFound("ARTWORK_NOT_FOUND","Artwork was not found."));
            var reservation=reservations.findById(a.getReservationId()).orElseThrow(()->notFound("RESERVATION_NOT_FOUND","An active artwork reservation is required."));
            if(!"ACTIVE".equals(reservation.getStatus()) || !"Reserved".equals(artwork.getCommercialStatus()))
                throw conflict("DIRECT_SALE_COMMITMENT_NOT_ACTIVE","A direct-sale transaction requires an active reservation.");
            buyer=a.getBuyerId(); artist=artwork.getArtistId(); artworkId=artwork.getId(); terms=a.getTerms();
        } else {
            CommissionRequest c=commissions.findById(request.sourceId()).orElseThrow(()->notFound("COMMISSION_NOT_FOUND","Commission was not found."));
            if(c.getStatus()!=CommissionStatus.AGREED && c.getStatus()!=CommissionStatus.IN_PROGRESS)
                throw conflict("COMMISSION_NOT_AGREED","A transaction requires an accepted commission agreement.");
            buyer=c.getBuyerId(); artist=c.getArtistId(); commissionId=c.getId();
            terms=("Commission: "+c.getBrief()+"; agreed price ETB "+(c.getProposedPriceEtb()==null?c.getBudgetEtb():c.getProposedPriceEtb()));
            if (terms.length()>1000) terms=terms.substring(0,1000);
        }
        if(!actor.equals(buyer)&&!actor.equals(artist)) throw new DomainException(HttpStatus.FORBIDDEN,"TRANSACTION_PARTICIPANT_REQUIRED","Only a transaction participant can create it.");
        CommercialTransaction saved=transactions.save(CommercialTransaction.create(UUID.randomUUID(),type,request.sourceId(),buyer,artist,
                artworkId,commissionId,terms,request.paymentAmountEtb(),trim(request.paymentMethod()),trim(request.paymentReference())));
        return CommercialTransactionResponse.from(saved);
    }
    @Transactional(readOnly=true) public CommercialTransactionResponse get(UUID id) {
        var tx=transactions.findById(id).orElseThrow(()->notFound("TRANSACTION_NOT_FOUND","Transaction was not found."));
        requireParticipant(tx,users.requireCurrentUser().id()); return CommercialTransactionResponse.from(tx);
    }
    public CommercialTransactionResponse confirm(UUID id) {
        UUID actor=users.requireCurrentUser().id();
        CommercialTransaction tx=transactions.findByIdForUpdate(id).orElseThrow(()->notFound("TRANSACTION_NOT_FOUND","Transaction was not found."));
        if(!tx.getBuyerId().equals(actor)&&!tx.getArtistId().equals(actor)) throw new DomainException(HttpStatus.FORBIDDEN,"TRANSACTION_PARTICIPANT_REQUIRED","Only a transaction participant can confirm completion.");
        boolean completed;
        try { completed=tx.confirm(actor,Instant.now()); } catch(IllegalArgumentException e) { throw new DomainException(HttpStatus.FORBIDDEN,"TRANSACTION_PARTICIPANT_REQUIRED",e.getMessage()); }
        if(completed && tx.getArtworkId()!=null) {
            Artwork artwork=artworks.findByIdForUpdate(tx.getArtworkId()).orElseThrow(()->notFound("ARTWORK_NOT_FOUND","Artwork was not found."));
            if (tx.getSourceType() == CommercialTransaction.SourceType.DIRECT_SALE) {
                PurchaseAgreement agreement = agreements.findById(tx.getSourceId())
                        .orElseThrow(() -> notFound("PURCHASE_AGREEMENT_NOT_FOUND", "Purchase agreement was not found."));
                ArtworkReservation reservation = reservations.findById(agreement.getReservationId())
                        .orElseThrow(() -> notFound("RESERVATION_NOT_FOUND", "Reservation was not found."));
                if (!"ACTIVE".equals(reservation.getStatus()))
                    throw conflict("DIRECT_SALE_COMMITMENT_NOT_ACTIVE", "The direct-sale reservation is no longer active.");
                reservation.release("COMPLETED: both transaction participants confirmed.", true);
            }
            artwork.markSold();
        }
        if(completed && tx.getCommissionId()!=null) commissions.findById(tx.getCommissionId()).ifPresent(c->{ if(c.getStatus()!=CommissionStatus.COMPLETED) c.markCommerciallyCompleted(); });
        return CommercialTransactionResponse.from(tx);
    }
    private void requireParticipant(CommercialTransaction tx,UUID actor) { if(!tx.getBuyerId().equals(actor)&&!tx.getArtistId().equals(actor)) throw new DomainException(HttpStatus.FORBIDDEN,"TRANSACTION_PARTICIPANT_REQUIRED","Only a transaction participant can access it."); }
    private DomainException notFound(String code,String message){return new DomainException(HttpStatus.NOT_FOUND,code,message);}
    private DomainException conflict(String code,String message){return new DomainException(HttpStatus.CONFLICT,code,message);}
    private String trim(String s){return s==null||s.isBlank()?null:s.trim();}
}
