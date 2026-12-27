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
    @Column(name = "reviewer_id", nullable = false) private UUID reviewerId;
    @Column(name = "reviewee_id", nullable = false) private UUID revieweeId;
    @Column(nullable = false) private int rating;
    @Column(length = 1000) private String comment;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    protected TransactionReview() { }
    public static TransactionReview create(UUID id, UUID transactionId, UUID reviewerId, UUID revieweeId,
            int rating, String comment) {
        TransactionReview review=new TransactionReview(); review.id=id; review.transactionId=transactionId;
        review.reviewerId=reviewerId; review.revieweeId=revieweeId; review.rating=rating;
        review.comment=comment==null||comment.isBlank()?null:comment.trim(); review.createdAt=Instant.now(); return review;
    }
    public UUID getId(){return id;} public UUID getTransactionId(){return transactionId;} public UUID getReviewerId(){return reviewerId;}
    public UUID getRevieweeId(){return revieweeId;} public int getRating(){return rating;} public String getComment(){return comment;} public Instant getCreatedAt(){return createdAt;}
}
