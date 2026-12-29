package com.artcenter.trust.infrastructure;

import com.artcenter.trust.domain.ModerationAppeal;
import com.artcenter.trust.domain.ModerationAppealStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ModerationAppealRepository extends JpaRepository<ModerationAppeal, UUID> {

    List<ModerationAppeal> findAllByAppellantIdOrderBySubmittedAtDesc(UUID appellantId);

    List<ModerationAppeal> findAllByStatusOrderBySubmittedAtAsc(ModerationAppealStatus status);

    boolean existsByEnforcementIdAndAppellantIdAndStatus(
            UUID enforcementId, UUID appellantId, ModerationAppealStatus status);

    boolean existsByEnforcementIdAndAppellantId(UUID enforcementId, UUID appellantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from ModerationAppeal a where a.id = :id")
    Optional<ModerationAppeal> findByIdForUpdate(@Param("id") UUID id);
}
