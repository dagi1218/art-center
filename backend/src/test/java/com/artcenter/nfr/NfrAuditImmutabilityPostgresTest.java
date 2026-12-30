package com.artcenter.nfr;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.admin.domain.AuditLogEntry;
import com.artcenter.admin.infrastructure.AuditLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.sql.init.mode=never"
})
@ActiveProfiles("test")
class NfrAuditImmutabilityPostgresTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private AuditTrailPort auditTrailPort;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void postgresTriggerRejectsOrdinaryUpdatesAndDeletesOfAuditRows() {
        String targetId = "nfr-audit-" + UUID.randomUUID();
        auditTrailPort.record(
                UUID.randomUUID(),
                "NFR_AUDIT_CHECK",
                "SYSTEM",
                targetId,
                null,
                "RECORDED",
                "ART-115 immutability verification"
        );

        List<AuditLogEntry> stored = auditLogRepository.findAllByTargetTypeAndTargetId("SYSTEM", targetId);
        assertThat(stored).hasSize(1);
        UUID id = stored.get(0).getId();

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE audit_logs SET reason = ? WHERE id = ?",
                "tampered",
                id
        )).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("immutable");

        assertThatThrownBy(() -> jdbcTemplate.update(
                "DELETE FROM audit_logs WHERE id = ?",
                id
        )).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("immutable");

        AuditLogEntry unchanged = auditLogRepository.findById(id).orElseThrow();
        assertThat(unchanged.getReason()).isEqualTo("ART-115 immutability verification");
        assertThat(unchanged.getAction()).isEqualTo("NFR_AUDIT_CHECK");
    }
}
