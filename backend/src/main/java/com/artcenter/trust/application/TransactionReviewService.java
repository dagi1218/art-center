package com.artcenter.trust.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.application.UserDisplayNameLookupPort;
import com.artcenter.sales.application.CommercialTransactionLookupPort;
import com.artcenter.sales.domain.CommercialTransaction;
import com.artcenter.trust.api.*;
import com.artcenter.trust.domain.TransactionReview;
import com.artcenter.trust.infrastructure.TransactionReviewRepository;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service @Transactional
public class TransactionReviewService {
    private final TransactionReviewRepository reviews;
    private final CommercialTransactionLookupPort transactions;
    private final CurrentUserPort users;
    private final UserDisplayNameLookupPort displayNames;
    private final AuditTrailPort auditTrail;
    public TransactionReviewService(TransactionReviewRepository reviews, CommercialTransactionLookupPort transactions,
            CurrentUserPort users, UserDisplayNameLookupPort displayNames, AuditTrailPort auditTrail) {
        this.reviews=reviews; this.transactions=transactions; this.users=users; this.displayNames=displayNames; this.auditTrail=auditTrail;
    }
    public ReviewResponse submit(CreateReviewRequest request) {
        UUID reviewer=users.requireCurrentUser().id();
        CommercialTransaction tx=transactions.findByIdForUpdate(request.transactionId()).orElseThrow(()->
                new DomainException(HttpStatus.NOT_FOUND,"TRANSACTION_NOT_FOUND","Transaction was not found."));
        if(tx.getStatus()!=CommercialTransaction.Status.COMPLETED)
            throw new DomainException(HttpStatus.CONFLICT,"TRANSACTION_NOT_COMPLETED","A review can only be submitted after both participants confirm completion.");
        UUID reviewee;
        if(tx.getBuyerId().equals(reviewer)) reviewee=tx.getArtistId();
        else if(tx.getArtistId().equals(reviewer)) reviewee=tx.getBuyerId();
        else throw new DomainException(HttpStatus.FORBIDDEN,"TRANSACTION_PARTICIPANT_REQUIRED","Only transaction participants can review one another.");
        if(reviews.existsByTransactionIdAndReviewerId(tx.getId(),reviewer))
            throw new DomainException(HttpStatus.CONFLICT,"TRANSACTION_REVIEW_ALREADY_SUBMITTED","You have already reviewed this transaction.");
        TransactionReview review=reviews.save(TransactionReview.create(UUID.randomUUID(),tx.getId(),tx.getCommissionId(),reviewer,reviewee,
                request.rating(),request.comment()));
        auditTrail.record(reviewer,"REVIEW_PUBLISHED","REVIEW",review.getId().toString(),null,
                TransactionReview.VisibilityStatus.PUBLISHED.name(),"Eligible transaction review published immediately.");
        return ReviewResponse.from(review,displayName(reviewer));
    }
    public TransactionReview hide(UUID reviewId, UUID moderatorId, String reason) {
        TransactionReview review=reviews.findByIdForUpdate(reviewId).orElseThrow(()->
                new DomainException(HttpStatus.NOT_FOUND,"REVIEW_NOT_FOUND","Review was not found."));
        if(review.hide(java.time.Instant.now())) {
            reviews.save(review);
        }
        return review;
    }
    @Transactional(readOnly=true) public ReviewPageResponse listForArtist(UUID artistId,int page,int size) {
        if(page<0||size<1||size>100) throw new DomainException(HttpStatus.BAD_REQUEST,"INVALID_PAGE","Page must be non-negative and size must be between 1 and 100.");
        Page<ReviewResponse> result=reviews.findAllByRevieweeIdAndVisibilityStatusOrderByCreatedAtDescIdDesc(
                artistId,TransactionReview.VisibilityStatus.PUBLISHED,PageRequest.of(page,size))
                .map(r->ReviewResponse.from(r,displayName(r.getReviewerId())));
        return ReviewPageResponse.from(result);
    }
    private String displayName(UUID userId) { return displayNames.findDisplayNameById(userId).orElse("ArtCenter member"); }
}
