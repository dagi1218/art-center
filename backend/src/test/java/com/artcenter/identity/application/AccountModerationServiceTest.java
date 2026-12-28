
package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.communication.application.PlatformNotificationEvent;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.identity.domain.RefreshToken;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.AccountLifecycleEventRepository;
import com.artcenter.identity.infrastructure.RefreshTokenRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.common.exception.DomainException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountModerationServiceTest {

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private AccountLifecycleEventRepository lifecycleEventRepository;

    @Mock
    private AuditTrailPort auditTrailPort;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private AccountModerationService service;

    @BeforeEach
    void setUp() {
        service = new AccountModerationService(
                userAccountRepository,
                refreshTokenRepository,
                lifecycleEventRepository,
                auditTrailPort,
                eventPublisher
        );
    }

    @Test
    void shouldSuspendAccountRevokeRefreshTokensAndPublishNotification() {
        UUID accountId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();

        UserAccount account = new UserAccount(
                accountId,
                "artist@example.com",
                null,
                "Artist",
                "One",
                true,
                true,
                "ACTIVE"
        );

        RefreshToken token = new RefreshToken(
                UUID.randomUUID(),
                accountId,
                "a".repeat(64),
                Instant.now().plusSeconds(3600)
        );

        when(userAccountRepository.findById(accountId))
                .thenReturn(Optional.of(account));
        when(refreshTokenRepository.findAllByUserIdAndRevokedAtIsNull(accountId))
                .thenReturn(List.of(token));

        service.suspendAccount(accountId, reportId);

        assertEquals("SUSPENDED", account.getAccountStatus());
        assertNotNull(token.getRevokedAt());

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);

        verify(eventPublisher).publishEvent(eventCaptor.capture());

        assertInstanceOf(PlatformNotificationEvent.class, eventCaptor.getValue());

        PlatformNotificationEvent notification =
                (PlatformNotificationEvent) eventCaptor.getValue();

        assertEquals(NotificationCategory.MODERATION, notification.category());
        assertEquals(accountId, notification.recipientId());
        assertEquals("MODERATION_ACTION", notification.sourceEventType());
        assertEquals(reportId.toString(), notification.sourceEventId());
    }

    @Test
    void shouldNotPublishNotificationWhenAccountDoesNotExist() {
        UUID accountId = UUID.randomUUID();

        when(userAccountRepository.findById(accountId))
                .thenReturn(Optional.empty());

        assertThrows(DomainException.class,
                () -> service.suspendAccount(accountId, UUID.randomUUID()));

        verifyNoInteractions(refreshTokenRepository, eventPublisher);
    }
}
