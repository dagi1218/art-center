package com.artcenter.communication.application;

import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.identity.application.ArtistApplicationSubmittedEvent;
import com.artcenter.identity.application.ArtistInvitationAcceptedEvent;
import com.artcenter.identity.application.ArtistInvitationIssuedEvent;
import com.artcenter.identity.application.UserLookupPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PlatformNotificationEventListenerTest {

    @Mock
    private NotificationGenerationPort notificationGenerationPort;

    @Mock
    private UserLookupPort userLookupPort;

    @InjectMocks
    private PlatformNotificationEventListener listener;

    @Test
    void messageCreatedEventNotifiesOnlyRecipientsWithoutLeakingPrivateBody() {
        UUID messageId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();

        listener.onMessageCreated(new MessageCreatedEvent(
                messageId,
                conversationId,
                senderId,
                List.of(senderId, recipientId, recipientId),
                Instant.now()
        ));

        ArgumentCaptor<GenerateNotificationCommand> captor = ArgumentCaptor.forClass(GenerateNotificationCommand.class);
        verify(notificationGenerationPort, times(1)).generate(captor.capture());

        GenerateNotificationCommand cmd = captor.getValue();
        assertThat(cmd.recipientId()).isEqualTo(recipientId);
        assertThat(cmd.category()).isEqualTo(NotificationCategory.MESSAGES);
        assertThat(cmd.sourceEventType()).isEqualTo("MESSAGE_CREATED");
        assertThat(cmd.sourceEventId()).isEqualTo(messageId.toString());
        assertThat(cmd.body()).doesNotContain(senderId.toString()).doesNotContain(conversationId.toString());
    }

    @Test
    void onboardingAndSecurityEventsMapToSecurityNotificationsSafely() {
        UUID applicantId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        listener.onArtistApplicationSubmitted(new ArtistApplicationSubmittedEvent(
                appId, applicantId, "artist@example.com", "Selam Studio", Instant.now()
        ));

        UUID invitationId = UUID.randomUUID();
        UUID invitedUserId = UUID.randomUUID();
        when(userLookupPort.findUserIdByEmail("invitee@example.com")).thenReturn(Optional.of(invitedUserId));
        listener.onArtistInvitationIssued(new ArtistInvitationIssuedEvent(
                invitationId, UUID.randomUUID(), "invitee@example.com", Instant.now().plusSeconds(3600)
        ));
        listener.onArtistInvitationAccepted(new ArtistInvitationAcceptedEvent(
                invitationId, invitedUserId, "invitee@example.com", Instant.now()
        ));

        verify(notificationGenerationPort, times(3)).generate(any());
    }

    @Test
    void notificationPersistenceFailureNeverPropagatesOrCorruptsOriginatingAction() {
        when(notificationGenerationPort.generate(any()))
                .thenThrow(new IllegalStateException("Simulated notification store outage"));

        assertThatCode(() -> listener.onPlatformNotification(new PlatformNotificationEvent(
                NotificationCategory.AUCTIONS,
                UUID.randomUUID(),
                "Outbid notice",
                "Another collector placed a higher bid.",
                "AUCTION_OUTBID",
                UUID.randomUUID().toString(),
                Instant.now()
        ))).doesNotThrowAnyException();
    }
}
