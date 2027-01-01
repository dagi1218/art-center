package com.artcenter.communication.application;

import com.artcenter.communication.api.NotificationPreferenceUpdate;
import com.artcenter.communication.api.NotificationPreferencesRequest;
import com.artcenter.auction.application.AuctionLifecycleEvent;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.EmailMessage;
import com.artcenter.communication.domain.Notification;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.communication.domain.NotificationEmailAttempt;
import com.artcenter.communication.domain.NotificationEmailDelivery;
import com.artcenter.communication.domain.NotificationEmailDeliveryStatus;
import com.artcenter.communication.domain.NotificationPreference;
import com.artcenter.communication.infrastructure.NotificationEmailAttemptRepository;
import com.artcenter.communication.infrastructure.NotificationEmailDeliveryRepository;
import com.artcenter.communication.infrastructure.NotificationPreferenceRepository;
import com.artcenter.communication.infrastructure.NotificationRepository;
import com.artcenter.exhibition.application.ExhibitionLifecycleEvent;
import com.artcenter.common.ports.EmailDeliveryResult;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "artcenter.notifications.email.scheduler-enabled=false",
        "artcenter.notifications.email.retry-delay-ms=0"
})
@ActiveProfiles("test")
class NotificationDeliveryIntegrationTest {

    @Autowired
    private NotificationGenerationPort notificationGenerationPort;

    @Autowired
    private NotificationEmailDeliveryService emailDeliveryService;

    @Autowired
    private NotificationPreferencesService preferencesService;

    @Autowired
    private NotificationInboxService inboxService;

    @Autowired
    private PlatformNotificationEventListener lifecycleListener;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationPreferenceRepository preferenceRepository;

    @Autowired
    private NotificationEmailDeliveryRepository deliveryRepository;

    @Autowired
    private NotificationEmailAttemptRepository attemptRepository;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @MockitoBean
    private com.artcenter.common.ports.EmailSenderPort emailSender;

    private final List<UUID> createdUserIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (UUID userId : createdUserIds) {
            notificationRepository.findAllByRecipientIdAndDeletedAtIsNullOrderByCreatedAtDesc(userId)
                    .forEach(notification -> {
                        Optional<NotificationEmailDelivery> delivery =
                                deliveryRepository.findByNotificationId(notification.getId());
                        delivery.ifPresent(value -> {
                            attemptRepository.deleteAll(
                                    attemptRepository.findAllByDeliveryIdOrderByAttemptedAtAsc(value.getId())
                            );
                            deliveryRepository.delete(value);
                        });
                        notificationRepository.delete(notification);
                    });
            preferenceRepository.deleteAll(
                    preferenceRepository.findAllByRecipientIdOrderByCategoryAsc(userId)
            );
            userAccountRepository.deleteById(userId);
        }
        createdUserIds.clear();
    }

    @Test
    void persistsInboxIndependentlyAndRetriesTransientEmailFailure() {
        UserAccount recipient = createUser("retry", true);
        Notification notification = generate(recipient, NotificationCategory.TRANSACTIONS);
        NotificationEmailDelivery delivery = deliveryFor(notification);

        when(emailSender.deliver(any()))
                .thenReturn(EmailDeliveryResult.failure(
                        "smtp",
                        "SMTP_DELIVERY_FAILED",
                        "Email provider could not deliver the message."
                ))
                .thenReturn(EmailDeliveryResult.success("smtp"));

        emailDeliveryService.process(delivery.getId());

        NotificationEmailDelivery afterFailure = deliveryRepository.findById(delivery.getId()).orElseThrow();
        assertThat(notificationRepository.findById(notification.getId())).isPresent();
        assertThat(afterFailure.getStatus()).isEqualTo(NotificationEmailDeliveryStatus.PENDING);
        assertThat(afterFailure.isRetryable()).isTrue();
        assertThat(afterFailure.getAttemptCount()).isEqualTo(1);
        assertThat(attemptRepository.findAllByDeliveryIdOrderByAttemptedAtAsc(delivery.getId()))
                .singleElement()
                .satisfies(attempt -> {
                    assertThat(attempt.isDelivered()).isFalse();
                    assertThat(attempt.isRetryable()).isTrue();
                    assertThat(attempt.getFailureCode()).isEqualTo("SMTP_DELIVERY_FAILED");
                });

        emailDeliveryService.process(delivery.getId());

        NotificationEmailDelivery delivered = deliveryRepository.findById(delivery.getId()).orElseThrow();
        assertThat(delivered.getStatus()).isEqualTo(NotificationEmailDeliveryStatus.SENT);
        assertThat(delivered.getAttemptCount()).isEqualTo(2);
        assertThat(attemptRepository.findAllByDeliveryIdOrderByAttemptedAtAsc(delivery.getId()))
                .extracting(NotificationEmailAttempt::isDelivered)
                .containsExactly(false, true);
    }

    @Test
    void recordsPermanentEmailFailuresWithoutSchedulingRetries() {
        UserAccount recipient = createUser("permanent", true);
        Notification notification = generate(recipient, NotificationCategory.SECURITY);
        NotificationEmailDelivery delivery = deliveryFor(notification);
        when(emailSender.deliver(any())).thenReturn(EmailDeliveryResult.failure(
                "smtp",
                "SMTP_AUTH_FAILED",
                "Email provider authentication failed."
        ));

        emailDeliveryService.process(delivery.getId());

        NotificationEmailDelivery failed = deliveryRepository.findById(delivery.getId()).orElseThrow();
        assertThat(failed.getStatus()).isEqualTo(NotificationEmailDeliveryStatus.FAILED);
        assertThat(failed.isRetryable()).isFalse();
        assertThat(failed.getNextAttemptAt()).isNull();
        assertThat(attemptRepository.findAllByDeliveryIdOrderByAttemptedAtAsc(delivery.getId()))
                .singleElement()
                .satisfies(attempt -> {
                    assertThat(attempt.isDelivered()).isFalse();
                    assertThat(attempt.isRetryable()).isFalse();
                    assertThat(attempt.getFailureCode()).isEqualTo("SMTP_AUTH_FAILED");
                });
    }

    @Test
    void doesNotQueueEmailForUnverifiedRecipientsOrDisabledEmailCategories() {
        UserAccount unverified = createUser("unverified", false);
        Notification unverifiedNotice = generate(unverified, NotificationCategory.MESSAGES);
        assertThat(deliveryRepository.findByNotificationId(unverifiedNotice.getId())).isEmpty();

        UserAccount optedOut = createUser("optout", true);
        authenticateAs(optedOut);
        preferencesService.updatePreferences(new NotificationPreferencesRequest(List.of(
                new NotificationPreferenceUpdate(NotificationCategory.AUCTIONS, false, false)
        )));
        Notification optedOutNotice = generate(optedOut, NotificationCategory.AUCTIONS);

        assertThat(notificationRepository.findById(optedOutNotice.getId())).isPresent();
        assertThat(deliveryRepository.findByNotificationId(optedOutNotice.getId())).isEmpty();
        assertThat(inboxService.getInbox(null, null, false, 0, 20).items())
                .noneMatch(item -> item.id().equals(optedOutNotice.getId()));
    }

    @Test
    void everyNotificationCategoryCreatesAnInboxRecordAndEmailDelivery() {
        UserAccount recipient = createUser("all-channel-categories", true);
        authenticateAs(recipient);

        for (NotificationCategory category : NotificationCategory.values()) {
            Notification notification = generate(recipient, category);
            assertThat(notificationRepository.findById(notification.getId())).isPresent();
            assertThat(deliveryRepository.findByNotificationId(notification.getId())).isPresent();
        }

        assertThat(inboxService.getInbox(null, null, false, 0, 20).items())
                .hasSize(NotificationCategory.values().length);
    }

    @Test
    void mandatoryAuctionNoticeBypassesEmailAndInAppOptOuts() {
        UserAccount recipient = createUser("mandatory", true);
        authenticateAs(recipient);
        preferencesService.updatePreferences(new NotificationPreferencesRequest(List.of(
                new NotificationPreferenceUpdate(NotificationCategory.AUCTIONS, false, false)
        )));
        UUID notificationId = notificationGenerationPort.generate(new GenerateNotificationCommand(
                recipient.getId(),
                NotificationCategory.AUCTIONS,
                "You won the auction",
                "Payment is due soon.",
                "AUCTION_WINNER",
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                "mandatory-correlation",
                "1",
                true
        )).orElseThrow();
        Notification notification = notificationRepository.findById(notificationId).orElseThrow();

        NotificationEmailDelivery delivery = deliveryFor(notification);
        when(emailSender.deliver(any())).thenReturn(EmailDeliveryResult.success("smtp"));
        emailDeliveryService.process(delivery.getId());

        assertThat(deliveryRepository.findById(delivery.getId()).orElseThrow().getStatus())
                .isEqualTo(NotificationEmailDeliveryStatus.SENT);
        assertThat(inboxService.getInbox(null, null, false, 0, 20).items())
                .extracting(item -> item.category())
                .contains("AUCTIONS");
        assertThat(notification.isMandatory()).isTrue();
    }

    @Test
    void renderedLifecycleEmailsDoNotExposeBidderOrPrivateExhibitionDetails() {
        UserAccount recipient = createUser("rendered-lifecycle", true);
        UUID bidderId = UUID.randomUUID();
        UUID auctionId = UUID.randomUUID();
        UUID auctionEventId = UUID.randomUUID();
        lifecycleListener.onAuctionLifecycle(new AuctionLifecycleEvent(
                auctionEventId,
                auctionId,
                LifecycleNotificationType.AUCTION_OUTBID,
                Instant.parse("2026-12-31T10:15:30Z"),
                "rendered-auction-event",
                recipient.getId(),
                null
        ));
        Notification auctionNotice = notificationRepository
                .findAllByRecipientIdAndDeletedAtIsNullOrderByCreatedAtDesc(recipient.getId())
                .stream()
                .filter(notification -> notification.getSourceEventId().equals(auctionEventId.toString()))
                .findFirst()
                .orElseThrow();
        when(emailSender.deliver(any())).thenReturn(EmailDeliveryResult.success("smtp"));
        emailDeliveryService.process(deliveryFor(auctionNotice).getId());

        UUID exhibitionId = UUID.randomUUID();
        UUID exhibitionEventId = UUID.randomUUID();
        lifecycleListener.onExhibitionLifecycle(new ExhibitionLifecycleEvent(
                exhibitionEventId,
                exhibitionId,
                LifecycleNotificationType.SELECTION_REJECTED,
                List.of(recipient.getId()),
                Instant.parse("2026-12-31T10:15:30Z"),
                "rendered-exhibition-event"
        ));
        Notification exhibitionNotice = notificationRepository
                .findAllByRecipientIdAndDeletedAtIsNullOrderByCreatedAtDesc(recipient.getId())
                .stream()
                .filter(notification -> notification.getSourceEventId().equals(exhibitionEventId.toString()))
                .findFirst()
                .orElseThrow();
        emailDeliveryService.process(deliveryFor(exhibitionNotice).getId());

        ArgumentCaptor<EmailMessage> messages = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailSender, org.mockito.Mockito.times(2)).deliver(messages.capture());
        String auctionRendered = messages.getAllValues().get(0).subject()
                + messages.getAllValues().get(0).textBody()
                + messages.getAllValues().get(0).htmlBody();
        String exhibitionRendered = messages.getAllValues().get(1).subject()
                + messages.getAllValues().get(1).textBody()
                + messages.getAllValues().get(1).htmlBody();

        assertThat(auctionRendered)
                .contains("Bidder identities are not shared")
                .doesNotContain(bidderId.toString(), recipient.getId().toString(), auctionId.toString());
        assertThat(exhibitionRendered)
                .contains("Application update")
                .doesNotContain(exhibitionId.toString(), exhibitionEventId.toString(),
                        "draft", "curator", "private", "reviewer");
    }

    @Test
    void persistsAllCategoriesPerAccountWithoutChangingOtherCategoriesOrAccounts() {
        UserAccount firstUser = createUser("preferences-first", true);
        UserAccount secondUser = createUser("preferences-second", true);

        authenticateAs(firstUser);
        List<NotificationPreferenceUpdate> allCategories = java.util.Arrays.stream(NotificationCategory.values())
                .map(category -> new NotificationPreferenceUpdate(
                        category,
                        false,
                        category == NotificationCategory.MESSAGES
                ))
                .toList();
        var firstUserPreferences = preferencesService.updatePreferences(
                new NotificationPreferencesRequest(allCategories)
        );

        assertThat(firstUserPreferences.categories())
                .extracting(item -> item.category())
                .containsExactly(NotificationCategory.values());
        assertThat(firstUserPreferences.categories())
                .allSatisfy(item -> {
                    assertThat(item.inAppEnabled()).isEqualTo(item.essential());
                    assertThat(item.emailEnabled()).isEqualTo(item.category() == NotificationCategory.MESSAGES);
                });
        assertThat(preferenceRepository.findAllByRecipientIdOrderByCategoryAsc(firstUser.getId()))
                .hasSize(NotificationCategory.values().length);

        authenticateAs(secondUser);
        assertThat(preferencesService.getPreferences().categories())
                .allSatisfy(item -> {
                    assertThat(item.inAppEnabled()).isTrue();
                    assertThat(item.emailEnabled()).isTrue();
                });
        preferencesService.updatePreferences(new NotificationPreferencesRequest(List.of(
                new NotificationPreferenceUpdate(NotificationCategory.MESSAGES, true, false)
        )));
        assertThat(preferenceRepository.findAllByRecipientIdOrderByCategoryAsc(secondUser.getId()))
                .hasSize(1);

        authenticateAs(firstUser);
        var unchangedFirstUserPreferences = preferencesService.getPreferences();
        assertThat(unchangedFirstUserPreferences.categories())
                .filteredOn(item -> item.category() == NotificationCategory.MESSAGES)
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.inAppEnabled()).isFalse();
                    assertThat(item.emailEnabled()).isTrue();
                });
        assertThat(unchangedFirstUserPreferences.categories())
                .filteredOn(item -> item.category() == NotificationCategory.TRANSACTIONS)
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.inAppEnabled()).isTrue();
                    assertThat(item.emailEnabled()).isFalse();
                });
    }

    @Test
    void partialUpdatesLeaveUnrelatedCategoryPreferencesUnchanged() {
        UserAccount recipient = createUser("partial-update", true);
        authenticateAs(recipient);

        preferencesService.updatePreferences(new NotificationPreferencesRequest(List.of(
                new NotificationPreferenceUpdate(NotificationCategory.TRANSACTIONS, true, false)
        )));
        var afterSecondUpdate = preferencesService.updatePreferences(new NotificationPreferencesRequest(List.of(
                new NotificationPreferenceUpdate(NotificationCategory.FOLLOWED_ACCOUNTS, false, true)
        )));

        assertThat(afterSecondUpdate.categories())
                .filteredOn(item -> item.category() == NotificationCategory.TRANSACTIONS)
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.inAppEnabled()).isTrue();
                    assertThat(item.emailEnabled()).isFalse();
                });
        assertThat(afterSecondUpdate.categories())
                .filteredOn(item -> item.category() == NotificationCategory.FOLLOWED_ACCOUNTS)
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.inAppEnabled()).isFalse();
                    assertThat(item.emailEnabled()).isTrue();
                });
        assertThat(afterSecondUpdate.categories())
                .filteredOn(item -> item.category() == NotificationCategory.MESSAGES)
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.inAppEnabled()).isTrue();
                    assertThat(item.emailEnabled()).isTrue();
                });
    }

    @Test
    void storesSmsAndPushPreferencesIndependently() {
        UserAccount recipient = createUser("sms-push-preferences", true);
        authenticateAs(recipient);

        var response = preferencesService.updatePreferences(new NotificationPreferencesRequest(List.of(
                new NotificationPreferenceUpdate(
                        NotificationCategory.EXHIBITIONS,
                        true,
                        false,
                        false,
                        true
                )
        )));

        assertThat(response.categories())
                .filteredOn(item -> item.category() == NotificationCategory.EXHIBITIONS)
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.inAppEnabled()).isTrue();
                    assertThat(item.emailEnabled()).isFalse();
                    assertThat(item.smsEnabled()).isFalse();
                    assertThat(item.pushEnabled()).isTrue();
                });
    }

    @Test
    void duplicateCategoryUpdatesAreRejectedWithoutPersistingPartialChanges() {
        UserAccount recipient = createUser("duplicate-category", true);
        authenticateAs(recipient);
        NotificationPreferenceUpdate update =
                new NotificationPreferenceUpdate(NotificationCategory.MESSAGES, false, false);

        assertThatThrownBy(() -> preferencesService.updatePreferences(
                new NotificationPreferencesRequest(List.of(update, update))
        ))
                .isInstanceOfSatisfying(DomainException.class, exception -> {
                    assertThat(exception.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(exception.getCode()).isEqualTo("INVALID_NOTIFICATION_PREFERENCES");
                });
        assertThat(preferenceRepository.findAllByRecipientIdOrderByCategoryAsc(recipient.getId()))
                .isEmpty();
    }

    @Test
    void essentialInAppDeliveryCannotBeDisabledAndOptionalInAppCategoriesAreHidden() {
        UserAccount recipient = createUser("channels", true);
        authenticateAs(recipient);
        var preferences = preferencesService.updatePreferences(new NotificationPreferencesRequest(List.of(
                new NotificationPreferenceUpdate(NotificationCategory.MESSAGES, false, true),
                new NotificationPreferenceUpdate(NotificationCategory.TRANSACTIONS, false, false),
                new NotificationPreferenceUpdate(NotificationCategory.MODERATION, false, false),
                new NotificationPreferenceUpdate(NotificationCategory.SECURITY, false, false)
        )));

        assertThat(preferences.categories())
                .filteredOn(item -> item.essential())
                .hasSize(3)
                .allSatisfy(item -> {
                    assertThat(item.inAppEnabled()).isTrue();
                    assertThat(item.emailEnabled()).isFalse();
                });
        assertThat(preferences.categories())
                .filteredOn(item -> item.category() == NotificationCategory.SECURITY)
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.inAppEnabled()).isTrue();
                    assertThat(item.emailEnabled()).isFalse();
                });

        Notification message = generate(recipient, NotificationCategory.MESSAGES);
        Notification security = generate(recipient, NotificationCategory.SECURITY);
        assertThat(notificationRepository.findById(message.getId())).isPresent();
        assertThat(deliveryRepository.findByNotificationId(message.getId())).isPresent();
        assertThat(deliveryRepository.findByNotificationId(security.getId())).isEmpty();

        assertThat(inboxService.getInbox(null, null, false, 0, 20).items())
                .extracting(item -> item.category())
                .containsExactly("SECURITY");
        assertThat(notificationRepository.findById(security.getId())).isPresent();
    }

    private UserAccount createUser(String prefix, boolean verified) {
        UUID id = UUID.randomUUID();
        UserAccount user = userAccountRepository.save(new UserAccount(
                id,
                prefix + "-" + id.toString().substring(0, 8) + "@example.com",
                "+2519" + Math.abs(id.hashCode() % 100000000 + 10000000),
                "Notification",
                "Recipient",
                verified,
                true,
                verified ? "ACTIVE" : "PENDING_VERIFICATION"
        ));
        createdUserIds.add(id);
        return user;
    }

    private Notification generate(UserAccount recipient, NotificationCategory category) {
        UUID notificationId = notificationGenerationPort.generate(new GenerateNotificationCommand(
                recipient.getId(),
                category,
                "Notification title",
                "Notification summary",
                "DELIVERY_TEST",
                UUID.randomUUID().toString()
        )).orElseThrow();
        return notificationRepository.findById(notificationId).orElseThrow();
    }

    private NotificationEmailDelivery deliveryFor(Notification notification) {
        return deliveryRepository.findByNotificationId(notification.getId()).orElseThrow();
    }

    private void authenticateAs(UserAccount user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user.getEmail(), "N/A", Collections.emptyList())
        );
    }
}
