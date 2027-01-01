package com.artcenter.trust.api;
import com.artcenter.trust.domain.TransactionReview;
import java.time.Instant;
import java.util.UUID;
public record ReviewResponse(UUID id, UUID transactionId, UUID commissionId, UUID reviewerId, UUID revieweeId,
        String authorDisplayName, int rating, String comment, String visibilityStatus, Instant publishedAt, Instant hiddenAt, Instant createdAt) {
    public static ReviewResponse from(TransactionReview review, String displayName) { return new ReviewResponse(
            review.getId(),review.getTransactionId(),review.getCommissionId(),review.getReviewerId(),review.getRevieweeId(),displayName,
            review.getRating(),review.getComment(),review.getVisibilityStatus().name(),review.getPublishedAt(),review.getHiddenAt(),review.getCreatedAt()); }
}
