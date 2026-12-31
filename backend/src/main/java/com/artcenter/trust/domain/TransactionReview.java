package com.artcenter.trust.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "transaction_reviews", uniqueConstraints = @UniqueConstraint(
        name = "uq_transaction_reviews_reviewer", columnNames = {"transaction_id", "reviewer_id"}))
public class TransactionReview {
    @Id private UUID id;
    @Column(name = "transaction_id", nullable = false) private UUID transactionId;
    @Column(name = "commission_id") private UUID commissionId;
    @Column(name = "reviewer_id", nullable = false) private UUID reviewerId;
    @Column(name = "reviewee_id", nullable = false) private UUID revieweeId;
    @Column(nullable = false) private int rating;
    @Column(length = 1000) private String comment;
    @Enumerated(EnumType.STRING) @Column(name = "visibility_status", nullable = false, length = 24) private VisibilityStatus visibilityStatus;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "published_at", nullable = false, updatable = false) private Instant publishedAt;
    @Column(name = "hidden_at") private Instant hiddenAt;
    protected TransactionReview() { }
    public static TransactionReview create(UUID id, UUID transactionId, UUID reviewerId, UUID revieweeId,
            int rating, String comment) {
        return create(id, transactionId, null, reviewerId, revieweeId, rating, comment);
    }
    public static TransactionReview create(UUID id, UUID transactionId, UUID commissionId, UUID reviewerId, UUID revieweeId,
            int rating, String comment) {
        TransactionReview review=new TransactionReview(); review.id=id; review.transactionId=transactionId;
        review.commissionId=commissionId;
        review.reviewerId=reviewerId; review.revieweeId=revieweeId; review.rating=rating;
        review.comment=comment==null||comment.isBlank()?null:comment.trim(); review.visibilityStatus=VisibilityStatus.PUBLISHED;
        review.createdAt=Instant.now(); review.publishedAt=review.createdAt; return review;
    }
    public boolean hide(Instant at) { if(visibilityStatus==VisibilityStatus.HIDDEN) return false; visibilityStatus=VisibilityStatus.HIDDEN; hiddenAt=at; return true; }
    public boolean restoreAfterModerationAppeal() { if (visibilityStatus != VisibilityStatus.HIDDEN) return false; visibilityStatus = VisibilityStatus.PUBLISHED; hiddenAt = null; return true; }
    public UUID getId(){return id;} public UUID getTransactionId(){return transactionId;} public UUID getCommissionId(){return commissionId;} public UUID getReviewerId(){return reviewerId;}
    public UUID getRevieweeId(){return revieweeId;} public int getRating(){return rating;} public String getComment(){return comment;} public Instant getCreatedAt(){return createdAt;}
    public VisibilityStatus getVisibilityStatus(){return visibilityStatus;} public Instant getPublishedAt(){return publishedAt;} public Instant getHiddenAt(){return hiddenAt;}
    public enum VisibilityStatus { PUBLISHED, HIDDEN }
}
