package com.artcenter.sales.infrastructure;
import com.artcenter.sales.domain.CommercialTransaction;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;
public interface CommercialTransactionRepository extends JpaRepository<CommercialTransaction, UUID> {
    Optional<CommercialTransaction> findBySourceTypeAndSourceId(CommercialTransaction.SourceType type, UUID sourceId);
    boolean existsByArtworkIdAndStatus(UUID artworkId, CommercialTransaction.Status status);
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select t from CommercialTransaction t where t.id=:id")
    Optional<CommercialTransaction> findByIdForUpdate(@Param("id") UUID id);
}
