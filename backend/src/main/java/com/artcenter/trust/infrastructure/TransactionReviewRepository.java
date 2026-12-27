package com.artcenter.trust.infrastructure;
import com.artcenter.trust.domain.TransactionReview;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface TransactionReviewRepository extends JpaRepository<TransactionReview,UUID> {
    boolean existsByTransactionIdAndReviewerId(UUID transactionId, UUID reviewerId);
    Page<TransactionReview> findAllByRevieweeIdOrderByCreatedAtDescIdDesc(UUID revieweeId, Pageable pageable);
}
