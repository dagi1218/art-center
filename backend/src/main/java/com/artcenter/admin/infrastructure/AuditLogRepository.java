package com.artcenter.admin.infrastructure;

import com.artcenter.admin.domain.AuditLogEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLogEntry, UUID> {
    List<AuditLogEntry> findAllByTargetTypeAndTargetId(String targetType, String targetId);

    Page<AuditLogEntry> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    Page<AuditLogEntry> findAllByTargetTypeOrderByCreatedAtDescIdDesc(String targetType, Pageable pageable);
}
