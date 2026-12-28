package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.AccountModerationPort;
import com.artcenter.communication.application.PlatformNotificationEvent;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.identity.domain.AccountLifecycleEvent;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.AccountLifecycleEventRepository;
import com.artcenter.identity.infrastructure.RefreshTokenRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class AccountModerationService implements AccountModerationPort {

    private final UserAccountRepository userAccountRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AccountLifecycleEventRepository lifecycleEventRepository;
    private final AuditTrailPort auditTrailPort;
    private final ApplicationEventPublisher eventPublisher;

    public AccountModerationService(
            UserAccountRepository userAccountRepository,
            RefreshTokenRepository refreshTokenRepository,
            AccountLifecycleEventRepository lifecycleEventRepository,
            AuditTrailPort auditTrailPort,
            ApplicationEventPublisher eventPublisher
    ) {
        this.userAccountRepository = userAccountRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.lifecycleEventRepository = lifecycleEventRepository;
        this.auditTrailPort = auditTrailPort;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public void suspendAccount(UUID accountId, UUID reportId) {
        UserAccount account = userAccountRepository.findById(accountId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "ACCOUNT_NOT_FOUND",
                        "The reported account could not be found."
                ));

        String previous = account.getAccountStatus();
        String reason = "Suspended after moderation review of report " + reportId;
        account.suspendForModeration();

        refreshTokenRepository
                .findAllByUserIdAndRevokedAtIsNull(accountId)
                .forEach(token -> token.revoke());

        lifecycleEventRepository.save(new AccountLifecycleEvent(
                UUID.randomUUID(),
                accountId,
                previous,
                "SUSPENDED",
                null,
                reason
        ));
        auditTrailPort.record(
                null,
                "ACCOUNT_STATUS_CHANGED",
                "USER",
                accountId.toString(),
                previous,
                "SUSPENDED",
                reason
        );

        eventPublisher.publishEvent(new PlatformNotificationEvent(
                NotificationCategory.MODERATION,
                accountId,
                "Account suspended after moderation review",
                "Your account was suspended following a review of a community-guidelines report.",
                "MODERATION_ACTION",
                reportId.toString(),
                Instant.now()
        ));
    }
}