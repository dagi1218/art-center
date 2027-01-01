package com.artcenter.communication.application;

import com.artcenter.communication.domain.Notification;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.communication.infrastructure.NotificationRepository;
import com.artcenter.communication.infrastructure.NotificationAuditRepository;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class NotificationGenerationServiceTest {

    @Autowired
    private NotificationGenerationPort notificationGenerationPort;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationAuditRepository notificationAuditRepository;

    @Autowired
    private UserAccountRepository userAccountRepository;

    private final List<UUID> createdUserIds = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (UUID userId : createdUserIds) {
            notificationRepository.deleteAll(
                    notificationRepository.findAllByRecipientIdAndDeletedAtIsNullOrderByCreatedAtDesc(userId)
            );
            userAccountRepository.deleteById(userId);
        }
        createdUserIds.clear();
    }

    private UserAccount createPersistedUser(String prefix) {
        UUID id = UUID.randomUUID();
        UserAccount user = userAccountRepository.save(new UserAccount(
                id,
                prefix + "-" + id.toString().substring(0, 8) + "@example.com",
                "+2519" + Math.abs(id.hashCode() % 100000000 + 10000000),
                "Test",
                "Recipient",
                true,
                true,
                "ACTIVE"
        ));
        createdUserIds.add(user.getId());
        return user;
    }

    @Test
    void generatesNotificationsForAllSevenSrsCategories() {
        UserAccount recipient = createPersistedUser("allcat");

        for (NotificationCategory category : NotificationCategory.values()) {
            Optional<UUID> id = notificationGenerationPort.generate(new GenerateNotificationCommand(
                    recipient.getId(),
                    category,
                    "Update in " + category.name(),
                    "Safe event summary for " + category.name(),
                    "EVENT_" + category.name(),
                    UUID.randomUUID().toString()
            ));
            assertThat(id).isPresent();
        }

        List<Notification> saved = notificationRepository
                .findAllByRecipientIdAndDeletedAtIsNullOrderByCreatedAtDesc(recipient.getId());
        assertThat(saved).hasSize(NotificationCategory.values().length);
        assertThat(saved)
                .extracting(Notification::getCategory)
                .containsExactlyInAnyOrder(NotificationCategory.values());
    }

    @Test
    void preventsDuplicateLogicalNotificationsOnRetry() {
        UserAccount recipient = createPersistedUser("dedupe");
        String eventId = UUID.randomUUID().toString();
        GenerateNotificationCommand command = new GenerateNotificationCommand(
                recipient.getId(),
                NotificationCategory.TRANSACTIONS,
                "Purchase confirmation",
                "Your artwork purchase was confirmed.",
                "SALE_CONFIRMED",
                eventId
        );

        Optional<UUID> first = notificationGenerationPort.generate(command);
        Optional<UUID> duplicateRetry = notificationGenerationPort.generate(command);

        assertThat(first).isPresent();
        assertThat(duplicateRetry).isEmpty();
        assertThat(notificationRepository
                .findAllByRecipientIdAndDeletedAtIsNullOrderByCreatedAtDesc(recipient.getId()))
                .hasSize(1);
    }

    @Test
    void concurrentDeliveryOfTheSameEventCreatesOneNotificationAndAuditEntry() throws Exception {
        UserAccount recipient = createPersistedUser("concurrent-dedupe");
        GenerateNotificationCommand command = new GenerateNotificationCommand(
                recipient.getId(),
                NotificationCategory.AUCTIONS,
                "Auction update",
                "An auction you follow has changed.",
                "AUCTION_UPDATED",
                UUID.randomUUID().toString()
        );
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Optional<UUID>> first = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to start concurrent notification delivery.");
                }
                return notificationGenerationPort.generate(command);
            });
            Future<Optional<UUID>> second = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to start concurrent notification delivery.");
                }
                return notificationGenerationPort.generate(command);
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            Optional<UUID> firstResult = first.get(10, TimeUnit.SECONDS);
            Optional<UUID> secondResult = second.get(10, TimeUnit.SECONDS);

            assertThat(List.of(firstResult, secondResult).stream().filter(Optional::isPresent)).hasSize(1);
            List<Notification> saved = notificationRepository
                    .findAllByRecipientIdAndDeletedAtIsNullOrderByCreatedAtDesc(recipient.getId());
            assertThat(saved).hasSize(1);
            assertThat(notificationAuditRepository.findAll())
                    .filteredOn(audit -> audit.getNotificationId().equals(saved.get(0).getId()))
                    .hasSize(1);
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void allowsSameSourceEventIdForDistinctRecipients() {
        UserAccount first = createPersistedUser("first");
        UserAccount second = createPersistedUser("second");
        String sharedEventId = UUID.randomUUID().toString();

        assertThat(notificationGenerationPort.generate(new GenerateNotificationCommand(
                first.getId(),
                NotificationCategory.EXHIBITIONS,
                "Exhibition opening",
                "An exhibition you are part of is now published.",
                "EXHIBITION_PUBLISHED",
                sharedEventId
        ))).isPresent();

        assertThat(notificationGenerationPort.generate(new GenerateNotificationCommand(
                second.getId(),
                NotificationCategory.EXHIBITIONS,
                "Exhibition opening",
                "An exhibition you are part of is now published.",
                "EXHIBITION_PUBLISHED",
                sharedEventId
        ))).isPresent();
    }

    @Test
    void persistsLifecycleTraceAndDispatchAuditWithTheNotification() {
        UserAccount recipient = createPersistedUser("trace");
        String sourceEventId = UUID.randomUUID().toString();
        String entityId = UUID.randomUUID().toString();
        String correlationId = UUID.randomUUID().toString();

        UUID notificationId = notificationGenerationPort.generate(new GenerateNotificationCommand(
                recipient.getId(),
                NotificationCategory.AUCTIONS,
                "You won the auction",
                "Payment is due soon.",
                "AUCTION_WINNER",
                sourceEventId,
                entityId,
                correlationId,
                "v2",
                true
        )).orElseThrow();

        Notification saved = notificationRepository.findById(notificationId).orElseThrow();
        assertThat(saved.getSourceEventType()).isEqualTo("AUCTION_WINNER");
        assertThat(saved.getSourceEventId()).isEqualTo(sourceEventId);
        assertThat(saved.getEntityId()).isEqualTo(entityId);
        assertThat(saved.getCorrelationId()).isEqualTo(correlationId);
        assertThat(saved.getTemplateVersion()).isEqualTo("v2");
        assertThat(saved.isMandatory()).isTrue();
        assertThat(notificationAuditRepository.findAll())
                .filteredOn(audit -> audit.getNotificationId().equals(notificationId))
                .hasSize(1);
    }

    @Test
    void skipsUnknownRecipientWithoutThrowing() {
        Optional<UUID> result = notificationGenerationPort.generate(new GenerateNotificationCommand(
                UUID.randomUUID(),
                NotificationCategory.SECURITY,
                "Security notice",
                "Account update notice.",
                "SECURITY_EVENT",
                UUID.randomUUID().toString()
        ));

        assertThat(result).isEmpty();
    }
}
