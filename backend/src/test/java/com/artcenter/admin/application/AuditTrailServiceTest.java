package com.artcenter.admin.application;

import com.artcenter.admin.domain.AuditLogEntry;
import com.artcenter.admin.infrastructure.AuditLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditTrailServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @InjectMocks
    private AuditTrailService auditTrailService;

    @Test
    void recordStripsCredentialMaterialAndKeepsOperationalReason() {
        when(auditLogRepository.save(any(AuditLogEntry.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UUID actorId = UUID.randomUUID();
        auditTrailService.record(
                actorId,
                "LOGIN_FAILED",
                "USER",
                actorId.toString(),
                "password=SuperSecret123!",
                "token=abc.def",
                "Reset used token=raw-reset-token and password=HiddenPass"
        );

        ArgumentCaptor<AuditLogEntry> saved = ArgumentCaptor.forClass(AuditLogEntry.class);
        verify(auditLogRepository).save(saved.capture());
        AuditLogEntry entry = saved.getValue();
        assertThat(entry.getActorId()).isEqualTo(actorId);
        assertThat(entry.getAction()).isEqualTo("LOGIN_FAILED");
        assertThat(entry.getPreviousState()).isEqualTo("password=[redacted]");
        assertThat(entry.getNewState()).isEqualTo("token=[redacted]");
        assertThat(entry.getReason()).doesNotContain("raw-reset-token", "HiddenPass", "SuperSecret123!");
        assertThat(entry.getReason()).contains("token=[redacted]", "password=[redacted]");
    }

    @Test
    void sanitizeLeavesOrdinaryOperationalTextUnchanged() {
        assertThat(AuditTrailService.sanitize("Existing refresh sessions revoked"))
                .isEqualTo("Existing refresh sessions revoked");
        assertThat(AuditTrailService.sanitize("Policy review")).isEqualTo("Policy review");
    }

    @Test
    void sanitizeRedactsJwtShapedValues() {
        String jwt = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.payload.signature";
        assertThat(AuditTrailService.sanitize("Bearer " + jwt)).isEqualTo("Bearer [redacted-token]");
    }
}
