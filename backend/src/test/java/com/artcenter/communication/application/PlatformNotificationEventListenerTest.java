
package com.artcenter.communication.application;

import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.identity.application.ArtistApplicationSubmittedEvent;
import com.artcenter.identity.application.ArtistApplicationDecisionEvent;
import com.artcenter.identity.application.ArtistInvitationAcceptedEvent;
import com.artcenter.identity.application.ArtistInvitationIssuedEvent;
import com.artcenter.identity.application.ArtistReinstatementDecisionEvent;
import com.artcenter.identity.application.ArtistReinstatementSubmittedEvent;
import com.artcenter.identity.application.RoleAuthorizationChangedEvent;
import com.artcenter.identity.domain.ApplicationStatus;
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

    @Mock
    private NotificationFailureTrackingService failureTrackingService;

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

        ArgumentCaptor<GenerateNotificationCommand> captor =
                ArgumentCaptor.forClass(GenerateNotificationCommand.class);

        verify(notificationGenerationPort, times(1)).generate(captor.capture());

        GenerateNotificationCommand cmd = captor.getValue();

        assertThat(cmd.recipientId()).isEqualTo(recipientId);
        assertThat(cmd.category()).isEqualTo(NotificationCategory.MESSAGES);
        assertThat(cmd.sourceEventType()).isEqualTo("MESSAGE_CREATED");
        assertThat(cmd.sourceEventId()).isEqualTo(messageId.toString());
        assertThat(cmd.body())
                .doesNotContain(senderId.toString())
                .doesNotContain(conversationId.toString());

        verifyNoInteractions(failureTrackingService);
    }

    @Test
    void onboardingAndSecurityEventsMapToSecurityNotificationsSafely() {
        UUID applicantId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();

        listener.onArtistApplicationSubmitted(new ArtistApplicationSubmittedEvent(
                appId,
                applicantId,
                "artist@example.com",
                "SelamStudio",
                Instant.now()
        ));

        UUID invitationId = UUID.randomUUID();
        UUID invitedUserId = UUID.randomUUID();

        when(userLookupPort.findUserIdByEmail("invitee@example.com"))
                .thenReturn(Optional.of(invitedUserId));

        listener.onArtistInvitationIssued(new ArtistInvitationIssuedEvent(
                invitationId,
                UUID.randomUUID(),
                "invitee@example.com",
                Instant.now().plusSeconds(3600)
        ));

        listener.onArtistInvitationAccepted(new ArtistInvitationAcceptedEvent(
                invitationId,
                invitedUserId,
                "invitee@example.com",
                Instant.now()
        ));

        verify(notificationGenerationPort, times(3)).generate(any());
        verifyNoInteractions(failureTrackingService);
    }

    @Test
    void artistDecisionAndAuthorizationLifecycleEventsNotifyTheApplicantSafely() {
        UUID artistId = UUID.randomUUID();
        UUID applicationId = UUID.randomUUID();
        UUID reinstatementId = UUID.randomUUID();
        Instant occurredAt = Instant.parse("2026-12-30T10:00:00Z");

        listener.onArtistApplicationDecision(new ArtistApplicationDecisionEvent(
                applicationId, artistId, UUID.randomUUID(), "Studio", ApplicationStatus.REJECTED,
                "Add stronger portfolio evidence.", occurredAt));
        listener.onRoleAuthorizationChanged(new RoleAuthorizationChangedEvent(
                artistId, "ARTIST", "SUSPEND", "ACTIVE", "SUSPENDED", UUID.randomUUID(),
                "Policy review.", occurredAt));
        listener.onArtistReinstatementSubmitted(new ArtistReinstatementSubmittedEvent(
                reinstatementId, artistId, occurredAt));
        listener.onArtistReinstatementDecision(new ArtistReinstatementDecisionEvent(
                reinstatementId, artistId, UUID.randomUUID(), ApplicationStatus.APPROVED,
                "Evidence reviewed.", occurredAt));

        ArgumentCaptor<GenerateNotificationCommand> captor =
                ArgumentCaptor.forClass(GenerateNotificationCommand.class);
        verify(notificationGenerationPort, times(4)).generate(captor.capture());
        assertThat(captor.getAllValues()).extracting(GenerateNotificationCommand::recipientId)
                .containsOnly(artistId);
        assertThat(captor.getAllValues()).extracting(GenerateNotificationCommand::sourceEventType)
                .containsExactly("ARTIST_APPLICATION_REJECTED", "ROLE_AUTHORIZATION_SUSPEND",
                        "ARTIST_REINSTATEMENT_SUBMITTED", "ARTIST_REINSTATEMENT_APPROVED");
        assertThat(captor.getAllValues().get(0).body()).contains("Add stronger portfolio evidence.");
        verifyNoInteractions(failureTrackingService);
    }

    @Test
    void notificationPersistenceFailureIsRecordedAndNeverPropagates() {
        UUID eventId = UUID.randomUUID();

        when(notificationGenerationPort.generate(any()))
                .thenThrow(new IllegalStateException("Simulated notification store outage"));

        assertThatCode(() -> listener.onPlatformNotification(
                newPlatformNotificationEvent(
                        NotificationCategory.AUCTIONS,
                        UUID.randomUUID(),
                        "Outbid notice",
                        "Another collector placed a higher bid.",
                        "AUCTION_OUTBID",
                        eventId.toString(),
                        Instant.now()
                )
        )).doesNotThrowAnyException();

        verify(failureTrackingService).record(
                eq("AUCTION_OUTBID"),
                any(IllegalStateException.class)
        );
    }

    @Test
    void invitationRecipientResolutionFailureIsRecordedSafely() {
        UUID invitationId = UUID.randomUUID();

        when(userLookupPort.findUserIdByEmail("invitee@example.com"))
                .thenThrow(new IllegalStateException("Simulated user lookup outage"));

        assertThatCode(() -> listener.onArtistInvitationIssued(
                new ArtistInvitationIssuedEvent(
                        invitationId,
                        UUID.randomUUID(),
                        "invitee@example.com",
                        Instant.now().plusSeconds(3600)
                )
        )).doesNotThrowAnyException();

        verify(failureTrackingService).record(
                eq("ARTIST_INVITATION_ISSUED"),
                any(IllegalStateException.class)
        );
    }

    @Test
    void failureTrackingFailureNeverPropagates() {
        when(notificationGenerationPort.generate(any()))
                .thenThrow(new IllegalStateException("Notification store outage"));

        doThrow(new IllegalStateException("Tracking database outage"))
                .when(failureTrackingService)
                .record(anyString(), any(RuntimeException.class));

        assertThatCode(() -> listener.onPlatformNotification(
                newPlatformNotificationEvent(
                        NotificationCategory.AUCTIONS,
                        UUID.randomUUID(),
                        "Auction update",
                        "An auction has been updated.",
                        "AUCTION_UPDATED",
                        UUID.randomUUID().toString(),
                        Instant.now()
                )
        )).doesNotThrowAnyException();

        verify(failureTrackingService).record(
                eq("AUCTION_UPDATED"),
                any(IllegalStateException.class)
        );
    }

    private PlatformNotificationEvent newPlatformNotificationEvent(
        NotificationCategory category,
        UUID recipientId,
        String title,
        String body,
        String sourceEventType,
        String sourceEventId,
        Instant createdAt
    ) {
        return new PlatformNotificationEvent(
                category,
                recipientId,
                title,
                body,
                sourceEventType,
                sourceEventId,
                createdAt
        );
    }
}
