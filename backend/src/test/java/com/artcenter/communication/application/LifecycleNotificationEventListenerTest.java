package com.artcenter.communication.application;

import com.artcenter.auction.application.AuctionLifecycleEvent;
import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionOutcome;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.auction.infrastructure.BidRepository;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.exhibition.application.ExhibitionLifecycleEvent;
import com.artcenter.identity.application.UserLookupPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LifecycleNotificationEventListenerTest {

    @Mock
    private NotificationGenerationPort generationPort;

    @Mock
    private UserLookupPort userLookupPort;

    @Mock
    private NotificationFailureTrackingService failureTrackingService;

    @Mock
    private AuctionRepository auctionRepository;

    @Mock
    private BidRepository bidRepository;

    @InjectMocks
    private PlatformNotificationEventListener listener;

    @Test
    void outbidEventTargetsOnlyDisplacedBidderAndNeverIncludesBidderIdentity() {
        UUID auctionId = UUID.randomUUID();
        UUID displacedBidder = UUID.randomUUID();
        UUID sourceEventId = UUID.randomUUID();

        listener.onAuctionLifecycle(new AuctionLifecycleEvent(
                sourceEventId,
                auctionId,
                LifecycleNotificationType.AUCTION_OUTBID,
                Instant.now(),
                "correlation-123",
                displacedBidder,
                null
        ));

        ArgumentCaptor<GenerateNotificationCommand> captor =
                ArgumentCaptor.forClass(GenerateNotificationCommand.class);
        verify(generationPort).generate(captor.capture());
        GenerateNotificationCommand command = captor.getValue();

        assertThat(command.recipientId()).isEqualTo(displacedBidder);
        assertThat(command.category()).isEqualTo(NotificationCategory.AUCTIONS);
        assertThat(command.body()).doesNotContain(displacedBidder.toString());
        assertThat(command.sourceEventId()).isEqualTo(sourceEventId.toString());
        assertThat(command.entityId()).isEqualTo(auctionId.toString());
        assertThat(command.correlationId()).isEqualTo("correlation-123");
        verifyNoInteractions(failureTrackingService);
        verifyNoInteractions(auctionRepository, bidRepository);
    }

    @Test
    void winnerNotificationIsMandatoryAndOnlySentToActualWinner() {
        UUID auctionId = UUID.randomUUID();
        UUID artistId = UUID.randomUUID();
        UUID winnerId = UUID.randomUUID();
        UUID otherBidderId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        Auction auction = Auction.create(
                auctionId, UUID.randomUUID(), artistId, new BigDecimal("10.00"), null, null,
                new BigDecimal("1.00"), Instant.now().minusSeconds(60), Instant.now().minusSeconds(1));
        auction.approve();
        auction.activate();
        auction.closeWithWinningBid(winnerId, UUID.randomUUID(), new BigDecimal("15.00"), Instant.now());

        when(auctionRepository.findById(auctionId)).thenReturn(Optional.of(auction));
        when(bidRepository.findDistinctBidderIdByAuctionIdAndStatus(auctionId, com.artcenter.auction.domain.BidStatus.ACTIVE))
                .thenReturn(List.of(winnerId, otherBidderId));

        listener.onAuctionLifecycle(new AuctionLifecycleEvent(
                eventId, auctionId, LifecycleNotificationType.AUCTION_CLOSED,
                Instant.now(), null, null, null));

        ArgumentCaptor<GenerateNotificationCommand> captor =
                ArgumentCaptor.forClass(GenerateNotificationCommand.class);
        verify(generationPort, times(5)).generate(captor.capture());
        List<GenerateNotificationCommand> commands = captor.getAllValues();

        GenerateNotificationCommand winnerNotice = commands.stream()
                .filter(command -> command.sourceEventType().equals("AUCTION_WINNER"))
                .findFirst()
                .orElseThrow();
        assertThat(winnerNotice.recipientId()).isEqualTo(winnerId);
        assertThat(winnerNotice.mandatory()).isTrue();
        assertThat(commands).noneMatch(command ->
                command.body().contains(winnerId.toString()) || command.body().contains(otherBidderId.toString()));
    }

    @Test
    void exhibitionEventUsesOnlySourceRecipientsAndDoesNotRenderPrivateContent() {
        UUID exhibitionId = UUID.randomUUID();
        UUID eligibleVisitor = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();

        listener.onExhibitionLifecycle(new ExhibitionLifecycleEvent(
                eventId,
                exhibitionId,
                LifecycleNotificationType.SELECTION_REJECTED,
                List.of(eligibleVisitor, eligibleVisitor),
                Instant.now(),
                "exhibition-correlation"
        ));

        ArgumentCaptor<GenerateNotificationCommand> captor =
                ArgumentCaptor.forClass(GenerateNotificationCommand.class);
        verify(generationPort).generate(captor.capture());
        GenerateNotificationCommand command = captor.getValue();

        assertThat(command.recipientId()).isEqualTo(eligibleVisitor);
        assertThat(command.category()).isEqualTo(NotificationCategory.EXHIBITIONS);
        assertThat(command.title() + command.body())
                .doesNotContain("draft", "curator", "private", "reviewer");
        assertThat(command.entityId()).isEqualTo(exhibitionId.toString());
        assertThat(command.sourceEventId()).isEqualTo(eventId.toString());
    }

    @Test
    void everyExhibitionLifecycleTemplateCanBeDispatchedToItsEventRecipients() {
        UUID exhibitionId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        int eventCount = 0;
        for (LifecycleNotificationType type : LifecycleNotificationType.values()) {
            if (type.category() != NotificationCategory.EXHIBITIONS) {
                continue;
            }
            listener.onExhibitionLifecycle(new ExhibitionLifecycleEvent(
                    UUID.randomUUID(),
                    exhibitionId,
                    type,
                    List.of(recipientId),
                    Instant.now(),
                    null
            ));
            eventCount++;
        }

        ArgumentCaptor<GenerateNotificationCommand> captor =
                ArgumentCaptor.forClass(GenerateNotificationCommand.class);
        verify(generationPort, times(eventCount)).generate(captor.capture());
        assertThat(captor.getAllValues())
                .allSatisfy(command -> {
                    assertThat(command.recipientId()).isEqualTo(recipientId);
                    assertThat(command.category()).isEqualTo(NotificationCategory.EXHIBITIONS);
                    assertThat(command.correlationId()).isNotBlank();
                    assertThat(command.templateVersion()).isEqualTo("1");
                });
    }

    @Test
    void unrelatedLifecycleTypeIsRejectedByExhibitionSource() {
        listener.onExhibitionLifecycle(new ExhibitionLifecycleEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                LifecycleNotificationType.AUCTION_WINNER,
                List.of(UUID.randomUUID()),
                Instant.now(),
                null
        ));

        verifyNoInteractions(generationPort);
    }

    @Test
    void paymentDeadlineEventNotifiesOnlyNamedWinnerAndIsMandatory() {
        UUID winnerId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        UUID auctionId = UUID.randomUUID();

        listener.onAuctionLifecycle(new AuctionLifecycleEvent(
                eventId,
                auctionId,
                LifecycleNotificationType.PAYMENT_DEADLINE,
                Instant.now(),
                null,
                winnerId,
                null
        ));

        ArgumentCaptor<GenerateNotificationCommand> captor =
                ArgumentCaptor.forClass(GenerateNotificationCommand.class);
        verify(generationPort).generate(captor.capture());
        assertThat(captor.getValue().recipientId()).isEqualTo(winnerId);
        assertThat(captor.getValue().sourceEventType()).isEqualTo("PAYMENT_DEADLINE");
        assertThat(captor.getValue().mandatory()).isTrue();
    }
}
