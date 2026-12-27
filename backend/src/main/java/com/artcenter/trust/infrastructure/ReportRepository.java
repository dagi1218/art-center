
package com.artcenter.trust.infrastructure;

import com.artcenter.trust.domain.Report;
import com.artcenter.trust.domain.ReportStatus;
import com.artcenter.trust.domain.ReportTargetType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReportRepository extends JpaRepository<Report, UUID> {

    List<Report> findAllByReporterIdOrderByCreatedAtDesc(UUID reporterId);

    List<Report> findAllByTargetTypeAndTargetIdOrderByCreatedAtDesc(
            ReportTargetType targetType,
            UUID targetId
    );

    List<Report> findAllByStatusOrderByCreatedAtAsc(ReportStatus status);

    boolean existsByReporterIdAndTargetTypeAndTargetId(
            UUID reporterId,
            ReportTargetType targetType,
            UUID targetId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Report r WHERE r.id = :reportId")
    Optional<Report> findByIdForUpdate(@Param("reportId") UUID reportId);
}
