package com.artcenter.sales.infrastructure;

import com.artcenter.sales.domain.CommissionHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CommissionHistoryRepository
        extends JpaRepository<CommissionHistory, UUID> {

    List<CommissionHistory> findAllByCommissionIdOrderByCreatedAtAscIdAsc(
            UUID commissionId
    );
}
