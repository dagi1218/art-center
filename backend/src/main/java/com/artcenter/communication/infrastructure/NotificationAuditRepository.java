package com.artcenter.communication.infrastructure;

import com.artcenter.communication.domain.NotificationAudit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface NotificationAuditRepository extends JpaRepository<NotificationAudit, UUID> {
}
