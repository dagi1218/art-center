package com.artcenter.trust.infrastructure;

import com.artcenter.trust.domain.ModerationEnforcement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ModerationEnforcementRepository
        extends JpaRepository<ModerationEnforcement, UUID> {

    List<ModerationEnforcement> findAllByReportIdOrderByCreatedAtAsc(UUID reportId);
}