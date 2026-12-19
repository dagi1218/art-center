package com.artcenter.communication.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.communication.api.NotificationItemResponse;
import com.artcenter.communication.api.NotificationPageResponse;
import com.artcenter.communication.domain.Notification;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.communication.infrastructure.NotificationRepository;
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
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class NotificationInboxServiceTest {

    @Autowired
    private NotificationInboxService inboxService;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private UserAccount createUser(String prefix) {
        UUID id = UUID.randomUUID();
        return userAccountRepository.save(new UserAccount(
                id,
                prefix + "-" + id.toString().substring(0, 8) + "@example.com",
                "+2519" + Math.abs(id.hashCode() % 100000000 + 10000000),
                "Inbox",
                "User",
                true,
                true,
                "ACTIVE"
        ));
    }

    private void authenticateAs(UserAccount user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user.getEmail(), "N/A", Collections.emptyList())
        );
    }

    private Notification saveNotification(UserAccount recipient, NotificationCategory category, String title) {
        return notificationRepository.saveAndFlush(new Notification(
                UUID.randomUUID(),
                recipient.getId(),
                category,
                title,
                "Notification detail for " + title,
                "EVENT_" + category.name(),
                UUID.randomUUID().toString()
        ));
    }

    @Test
    void listsOnlyOwnersNotificationsWithReadCategoryAndArchiveFilters() {
        UserAccount owner = createUser("owner");
        UserAccount outsider = createUser("outsider");

        Notification msgNotif = saveNotification(owner, NotificationCategory.MESSAGES, "Direct message");
        Notification auctionNotif = saveNotification(owner, NotificationCategory.AUCTIONS, "Outbid notice");
        saveNotification(outsider, NotificationCategory.MESSAGES, "Outsider private notification");

        authenticateAs(owner);

        NotificationPageResponse allActive = inboxService.getInbox(null, null, false, 0, 20);
        assertThat(allActive.totalElements()).isEqualTo(2);
        assertThat(allActive.unreadCount()).isEqualTo(2);

        inboxService.markRead(msgNotif.getId());

        NotificationPageResponse unreadOnly = inboxService.getInbox(false, null, false, 0, 20);
        assertThat(unreadOnly.items()).extracting(NotificationItemResponse::id)
                .containsExactly(auctionNotif.getId());
        assertThat(unreadOnly.unreadCount()).isEqualTo(1);

        NotificationPageResponse messagesOnly = inboxService.getInbox(null, "MESSAGES", false, 0, 20);
        assertThat(messagesOnly.items()).extracting(NotificationItemResponse::id)
                .containsExactly(msgNotif.getId());

        inboxService.archive(auctionNotif.getId());
        assertThat(inboxService.getInbox(null, null, false, 0, 20).totalElements()).isEqualTo(1);
        assertThat(inboxService.getInbox(null, null, true, 0, 20).totalElements()).isEqualTo(1);

        inboxService.unarchive(auctionNotif.getId());
        assertThat(inboxService.getInbox(null, null, false, 0, 20).totalElements()).isEqualTo(2);
    }

    @Test
    void nonOwnerReceives403WhenAccessingOrModifyingAnotherUsersNotification() {
        UserAccount owner = createUser("owner2");
        UserAccount outsider = createUser("outsider2");
        Notification ownersNote = saveNotification(owner, NotificationCategory.FOLLOWED_ACCOUNTS, "New artwork");

        authenticateAs(outsider);
        assertThatThrownBy(() -> inboxService.markRead(ownersNote.getId()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("NOTIFICATION_FORBIDDEN");
                });
    }

    @Test
    void softDeleteRequiresEssentialNotificationsToBeReadFirstAndKeepsUnderlyingRows() {
        UserAccount owner = createUser("essential");
        Notification securityNotice = saveNotification(owner, NotificationCategory.SECURITY, "Password updated");
        Notification regularNotice = saveNotification(owner, NotificationCategory.AUCTIONS, "Lot closed");

        authenticateAs(owner);

        assertThatThrownBy(() -> inboxService.deleteNotification(securityNotice.getId()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(de.getCode()).isEqualTo("ESSENTIAL_NOTIFICATION_MUST_BE_READ");
                });

        inboxService.markRead(securityNotice.getId());
        inboxService.deleteNotification(securityNotice.getId());
        inboxService.deleteNotification(regularNotice.getId());

        assertThat(inboxService.getInbox(null, null, false, 0, 20).totalElements()).isZero();
        assertThat(notificationRepository.findById(securityNotice.getId())).isPresent();
        assertThat(notificationRepository.findById(securityNotice.getId()).get().isDeleted()).isTrue();
    }
}
