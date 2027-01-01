package com.artcenter.trust.infrastructure;
import com.artcenter.trust.domain.TransactionReview;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.UUID;
public interface TransactionReviewRepository extends JpaRepository<TransactionReview,UUID> {
    boolean existsByTransactionIdAndReviewerId(UUID transactionId, UUID reviewerId);
    Page<TransactionReview> findAllByRevieweeIdAndVisibilityStatusOrderByCreatedAtDescIdDesc(UUID revieweeId, TransactionReview.VisibilityStatus status, Pageable pageable);
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select r from TransactionReview r where r.id=:id")
    java.util.Optional<TransactionReview> findByIdForUpdate(@Param("id") UUID id);
}
