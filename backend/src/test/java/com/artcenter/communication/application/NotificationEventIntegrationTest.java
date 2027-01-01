package com.artcenter.communication.application;

import com.artcenter.communication.domain.Conversation;
import com.artcenter.communication.domain.ConversationParticipant;
import com.artcenter.communication.domain.Notification;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.communication.infrastructure.ConversationParticipantRepository;
import com.artcenter.communication.infrastructure.ConversationRepository;
import com.artcenter.communication.infrastructure.MessageRepository;
import com.artcenter.communication.infrastructure.NotificationRepository;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class NotificationEventIntegrationTest {

    @Autowired
    private MessageService messageService;

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private ConversationParticipantRepository participantRepository;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private UUID senderId;
    private UUID recipientId;
    private UUID conversationId;

    @AfterEach
    void cleanup() {
        if (recipientId != null) {
            notificationRepository.deleteAll(
                    notificationRepository.findAllByRecipientIdAndDeletedAtIsNullOrderByCreatedAtDesc(recipientId)
            );
        }
        if (senderId != null) {
            notificationRepository.deleteAll(
                    notificationRepository.findAllByRecipientIdAndDeletedAtIsNullOrderByCreatedAtDesc(senderId)
            );
        }
        if (conversationId != null) {
            messageRepository.deleteAll(messageRepository.findAllByConversation_IdOrderByCreatedAtAscIdAsc(conversationId));
            participantRepository.deleteAll(participantRepository.findAllByConversation_Id(conversationId));
            conversationRepository.deleteById(conversationId);
        }
        if (senderId != null) {
            userAccountRepository.deleteById(senderId);
        }
        if (recipientId != null) {
            userAccountRepository.deleteById(recipientId);
        }
    }

    @Test
    void committedMessagePublishesAndPersistsPrivacySafeRecipientNotification() {
        senderId = UUID.randomUUID();
        recipientId = UUID.randomUUID();

        Conversation conversation = transactionTemplate.execute(status -> {
            userAccountRepository.save(new UserAccount(
                    senderId,
                    "sender-" + senderId.toString().substring(0, 8) + "@example.com",
                    "+2519" + Math.abs(senderId.hashCode() % 100000000 + 10000000),
                    "Sender",
                    "User",
                    true,
                    true,
                    "ACTIVE"
            ));
            userAccountRepository.save(new UserAccount(
                    recipientId,
                    "recipient-" + recipientId.toString().substring(0, 8) + "@example.com",
                    "+2519" + Math.abs(recipientId.hashCode() % 100000000 + 10000000),
                    "Recipient",
                    "User",
                    true,
                    true,
                    "ACTIVE"
            ));
            Conversation conv = conversationRepository.save(new Conversation(null, "notif-test-" + senderId));
            participantRepository.saveAll(List.of(
                    new ConversationParticipant(conv, senderId),
                    new ConversationParticipant(conv, recipientId)
            ));
            return conv;
        });

        assertThat(conversation).isNotNull();
        conversationId = conversation.getId();

        String secretMessageBody = "Confidential price negotiation details 99999 ETB";
        messageService.sendMessage(conversationId, senderId, secretMessageBody);

        List<Notification> recipientNotifications = notificationRepository
                .findAllByRecipientIdAndDeletedAtIsNullOrderByCreatedAtDesc(recipientId);
        assertThat(recipientNotifications).hasSize(1);
        assertThat(recipientNotifications.get(0).getCategory()).isEqualTo(NotificationCategory.MESSAGES);
        assertThat(recipientNotifications.get(0).getBody()).doesNotContain(secretMessageBody);
        assertThat(notificationRepository
                .findAllByRecipientIdAndDeletedAtIsNullOrderByCreatedAtDesc(senderId))
                .isEmpty();
    }
}
