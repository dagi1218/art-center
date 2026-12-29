
package com.artcenter.auction.application;

import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionStatus;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.artwork.application.ArtworkStatusService;
import com.artcenter.common.exception.DomainException;
import com.artcenter.communication.application.PlatformNotificationEvent;
import com.artcenter.communication.domain.NotificationCategory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuctionModerationServiceTest {

    @Mock
    private AuctionRepository auctionRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

        @Mock
        private ArtworkStatusService artworkStatusService;

    private AuctionModerationService service;

    @BeforeEach
    void setUp() {
        service = new AuctionModerationService(auctionRepository, eventPublisher, artworkStatusService);
    }

    @Test
    void shouldCancelAuctionAndPublishModerationNotification() {
        UUID auctionId = UUID.randomUUID();
        UUID artworkId = UUID.randomUUID();
        UUID artistId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();

        Auction auction = Auction.create(
                auctionId,
                artworkId,
                artistId,
                new BigDecimal("100.00"),
                null,
                null,
                new BigDecimal("10.00"),
                Instant.now().plusSeconds(3600),
                Instant.now().plusSeconds(7200)
        );

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        service.cancelAuction(auctionId, reportId);

        assertEquals(AuctionStatus.CANCELLED, auction.getStatus());
        assertNotNull(auction.getCancelledAt());
        assertTrue(auction.getCancellationReason().startsWith("Cancelled following moderation review. Report "));

        verify(auctionRepository).save(auction);

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);

        verify(eventPublisher).publishEvent(eventCaptor.capture());

        assertInstanceOf(PlatformNotificationEvent.class, eventCaptor.getValue());

        PlatformNotificationEvent notification =
                (PlatformNotificationEvent) eventCaptor.getValue();

        assertEquals(NotificationCategory.MODERATION, notification.category());
        assertEquals(artistId, notification.recipientId());
        assertEquals("MODERATION_ACTION", notification.sourceEventType());
        assertEquals(reportId.toString(), notification.sourceEventId());
    }

    @Test
    void shouldNotPublishNotificationWhenAuctionDoesNotExist() {
        UUID auctionId = UUID.randomUUID();

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.empty());

        assertThrows(DomainException.class,
                () -> service.cancelAuction(auctionId, UUID.randomUUID()));

        verify(auctionRepository, never()).save(any());
        verifyNoInteractions(eventPublisher);
    }
}
