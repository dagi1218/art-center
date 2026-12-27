package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.AccountModerationPort;
import com.artcenter.communication.application.PlatformNotificationEvent;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.identity.domain.UserAccount;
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
    private final ApplicationEventPublisher eventPublisher;

    public AccountModerationService(
            UserAccountRepository userAccountRepository,
            RefreshTokenRepository refreshTokenRepository,
            ApplicationEventPublisher eventPublisher
    ) {
        this.userAccountRepository = userAccountRepository;
        this.refreshTokenRepository = refreshTokenRepository;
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

        account.suspendForModeration();

        refreshTokenRepository
                .findAllByUserIdAndRevokedAtIsNull(accountId)
                .forEach(token -> token.revoke());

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