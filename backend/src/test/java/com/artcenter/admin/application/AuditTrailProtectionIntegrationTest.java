package com.artcenter.admin.application;

import com.artcenter.admin.infrastructure.AuditLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.dao.DataAccessException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class AuditTrailProtectionIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    }

    @Autowired
    private AuditTrailService auditTrailService;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void auditEntriesRejectUpdatesAndDeletesAtTheDatabaseBoundary() {
        String targetId = UUID.randomUUID().toString();
        auditTrailService.record(
                UUID.randomUUID(),
                "ACCOUNT_STATUS_CHANGED",
                "USER",
                targetId,
                "ACTIVE",
                "SUSPENDED",
                "Policy review"
        );

        assertThat(auditLogRepository.findAllByTargetTypeAndTargetId("USER", targetId))
                .hasSize(1);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE audit_logs SET reason = ? WHERE target_type = ? AND target_id = ?",
                "tampered",
                "USER",
                targetId
        )).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "DELETE FROM audit_logs WHERE target_type = ? AND target_id = ?",
                "USER",
                targetId
        )).isInstanceOf(DataAccessException.class);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT reason FROM audit_logs WHERE target_type = ? AND target_id = ?",
                String.class,
                "USER",
                targetId
        )).isEqualTo("Policy review");
        assertThat(auditLogRepository.findAllByTargetTypeAndTargetId("USER", targetId))
                .hasSize(1);

        UUID notificationId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO notification_dispatch_audits (
                    id, notification_id, recipient_id, source_event_type,
                    source_event_id, template_version, mandatory
                )
                VALUES (?, ?, ?, 'AUCTION_WINNER', ?, '1', TRUE)
                """,
                UUID.randomUUID(),
                notificationId,
                recipientId,
                UUID.randomUUID().toString()
        );

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE notification_dispatch_audits SET source_event_type = ? WHERE notification_id = ?",
                "TAMPERED",
                notificationId
        )).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "DELETE FROM notification_dispatch_audits WHERE notification_id = ?",
                notificationId
        )).isInstanceOf(DataAccessException.class);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT source_event_type FROM notification_dispatch_audits WHERE notification_id = ?",
                String.class,
                notificationId
        )).isEqualTo("AUCTION_WINNER");
    }
}
