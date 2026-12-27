
package com.artcenter.sales.application;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.communication.api.ConversationSummary;
import com.artcenter.communication.application.ConversationService;
import com.artcenter.communication.application.MessageService;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.application.UserLookupPort;
import com.artcenter.sales.api.ArtworkInquiryRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ArtworkInquiryServiceTest {

    @Mock
    private ArtworkRepository artworkRepository;

    @Mock
    private CurrentUserPort currentUserPort;

    @Mock
    private UserLookupPort userLookupPort;

    @Mock
    private ConversationService conversationService;

    @Mock
    private MessageService messageService;

    @InjectMocks
    private ArtworkInquiryService artworkInquiryService;

    private AuthenticatedUserSummary activeBuyer(UUID buyerId) {
        return new AuthenticatedUserSummary(
                buyerId, "buyer@example.com", true, true,
                "ACTIVE", Set.of("BUYER")
        );
    }

    private ConversationSummary conversation(
            UUID buyerId, UUID artistId, UUID artworkId
    ) {
        return new ConversationSummary(
                UUID.randomUUID(),
                List.of(buyerId, artistId),
                artworkId,
                "Interested in this artwork.",
                Instant.now()
        );
    }

    @Test
    void shouldSubmitArtworkSpecificInquirySuccessfully() {
        UUID buyerId = UUID.randomUUID();
        UUID artistId = UUID.randomUUID();
        UUID artworkId = UUID.randomUUID();

        Artwork artwork = mock(Artwork.class);

        when(currentUserPort.requireCurrentUser()).thenReturn(activeBuyer(buyerId));
        when(userLookupPort.isEligibleArtist(artistId)).thenReturn(true);
        when(artworkRepository.findById(artworkId)).thenReturn(Optional.of(artwork));

        when(artwork.getArtistId()).thenReturn(artistId);
        when(artwork.getLifecycleState()).thenReturn(LifecycleState.PUBLISHED);
        when(artwork.getVisibility()).thenReturn(Visibility.PUBLIC);

        ConversationSummary initial = conversation(buyerId, artistId, artworkId);
        ConversationSummary updated = new ConversationSummary(
                initial.id(), initial.participantIds(), artworkId,
                "Interested in this artwork.", Instant.now()
        );

        when(conversationService.startConversation(buyerId, artistId, artworkId))
                .thenReturn(initial);
        when(conversationService.getConversationSummary(initial.id(), buyerId))
                .thenReturn(updated);

        ArtworkInquiryRequest request = new ArtworkInquiryRequest(
                artistId, artworkId, "Interested in this artwork."
        );

        ConversationSummary result = artworkInquiryService.submitInquiry(request);

        assertEquals(initial.id(), result.id());
        assertEquals("Interested in this artwork.", result.lastMessagePreview());

        verify(messageService).sendMessage(
                initial.id(), buyerId, "Interested in this artwork."
        );
        verify(conversationService).getConversationSummary(initial.id(), buyerId);
    }

    @Test
    void shouldSubmitGeneralInquiryWithoutArtworkSuccessfully() {
        UUID buyerId = UUID.randomUUID();
        UUID artistId = UUID.randomUUID();

        when(currentUserPort.requireCurrentUser()).thenReturn(activeBuyer(buyerId));
        when(userLookupPort.isEligibleArtist(artistId)).thenReturn(true);

        ConversationSummary initial = conversation(buyerId, artistId, null);
        ConversationSummary updated = new ConversationSummary(
                initial.id(), initial.participantIds(), null,
                "I would like to know more about your work.", Instant.now()
        );

        when(conversationService.startConversation(buyerId, artistId, null))
                .thenReturn(initial);
        when(conversationService.getConversationSummary(initial.id(), buyerId))
                .thenReturn(updated);

        ArtworkInquiryRequest request = new ArtworkInquiryRequest(
                artistId, null, "I would like to know more about your work."
        );

        ConversationSummary result = artworkInquiryService.submitInquiry(request);

        assertEquals(initial.id(), result.id());
        assertNull(result.artworkId());

        verifyNoInteractions(artworkRepository);
        verify(messageService).sendMessage(
                initial.id(), buyerId,
                "I would like to know more about your work."
        );
        verify(conversationService).getConversationSummary(initial.id(), buyerId);
    }

    @Test
    void shouldRejectInactiveBuyer() {
        UUID artistId = UUID.randomUUID();

        AuthenticatedUserSummary buyer = new AuthenticatedUserSummary(
                UUID.randomUUID(), "buyer@example.com", true, true,
                "SUSPENDED", Set.of("BUYER")
        );

        when(currentUserPort.requireCurrentUser()).thenReturn(buyer);

        assertThrows(DomainException.class, () ->
                artworkInquiryService.submitInquiry(
                        new ArtworkInquiryRequest(
                                artistId, null, "Interested in your work."
                        )
                ));

        verifyNoInteractions(userLookupPort);
        verifyNoInteractions(artworkRepository);
        verifyNoInteractions(conversationService);
        verifyNoInteractions(messageService);
    }

    @Test
    void shouldRejectUserWithoutBuyerRole() {
        UUID artistId = UUID.randomUUID();

        AuthenticatedUserSummary user = new AuthenticatedUserSummary(
                UUID.randomUUID(), "artist@example.com", true, true,
                "ACTIVE", Set.of("ARTIST")
        );

        when(currentUserPort.requireCurrentUser()).thenReturn(user);

        assertThrows(DomainException.class, () ->
                artworkInquiryService.submitInquiry(
                        new ArtworkInquiryRequest(
                                artistId, null, "Interested in your work."
                        )
                ));

        verifyNoInteractions(userLookupPort);
        verifyNoInteractions(artworkRepository);
        verifyNoInteractions(conversationService);
        verifyNoInteractions(messageService);
    }

    @Test
    void shouldRejectIneligibleArtist() {
        UUID buyerId = UUID.randomUUID();
        UUID artistId = UUID.randomUUID();

        when(currentUserPort.requireCurrentUser()).thenReturn(activeBuyer(buyerId));
        when(userLookupPort.isEligibleArtist(artistId)).thenReturn(false);

        assertThrows(DomainException.class, () ->
                artworkInquiryService.submitInquiry(
                        new ArtworkInquiryRequest(
                                artistId, null, "Interested in your work."
                        )
                ));

        verifyNoInteractions(artworkRepository);
        verifyNoInteractions(conversationService);
        verifyNoInteractions(messageService);
    }

    @Test
    void shouldRejectInquiryToSelf() {
        UUID buyerId = UUID.randomUUID();

        when(currentUserPort.requireCurrentUser()).thenReturn(activeBuyer(buyerId));

        assertThrows(DomainException.class, () ->
                artworkInquiryService.submitInquiry(
                        new ArtworkInquiryRequest(
                                buyerId, null, "Interested in your work."
                        )
                ));

        verifyNoInteractions(userLookupPort);
        verifyNoInteractions(conversationService);
        verifyNoInteractions(messageService);
    }

    @Test
    void shouldRejectWhenArtworkDoesNotExist() {
        UUID buyerId = UUID.randomUUID();
        UUID artistId = UUID.randomUUID();
        UUID artworkId = UUID.randomUUID();

        when(currentUserPort.requireCurrentUser()).thenReturn(activeBuyer(buyerId));
        when(userLookupPort.isEligibleArtist(artistId)).thenReturn(true);
        when(artworkRepository.findById(artworkId)).thenReturn(Optional.empty());

        assertThrows(DomainException.class, () ->
                artworkInquiryService.submitInquiry(
                        new ArtworkInquiryRequest(
                                artistId, artworkId, "Interested in this artwork."
                        )
                ));

        verifyNoInteractions(conversationService);
        verifyNoInteractions(messageService);
    }

    @Test
    void shouldRejectArtworkBelongingToAnotherArtist() {
        UUID buyerId = UUID.randomUUID();
        UUID artistId = UUID.randomUUID();
        UUID differentArtistId = UUID.randomUUID();
        UUID artworkId = UUID.randomUUID();

        Artwork artwork = mock(Artwork.class);

        when(currentUserPort.requireCurrentUser()).thenReturn(activeBuyer(buyerId));
        when(userLookupPort.isEligibleArtist(artistId)).thenReturn(true);
        when(artworkRepository.findById(artworkId)).thenReturn(Optional.of(artwork));
        when(artwork.getArtistId()).thenReturn(differentArtistId);

        assertThrows(DomainException.class, () ->
                artworkInquiryService.submitInquiry(
                        new ArtworkInquiryRequest(
                                artistId, artworkId, "Interested in this artwork."
                        )
                ));

        verifyNoInteractions(conversationService);
        verifyNoInteractions(messageService);
    }

    @Test
    void shouldRejectUnpublishedArtwork() {
        UUID buyerId = UUID.randomUUID();
        UUID artistId = UUID.randomUUID();
        UUID artworkId = UUID.randomUUID();

        Artwork artwork = mock(Artwork.class);

        when(currentUserPort.requireCurrentUser()).thenReturn(activeBuyer(buyerId));
        when(userLookupPort.isEligibleArtist(artistId)).thenReturn(true);
        when(artworkRepository.findById(artworkId)).thenReturn(Optional.of(artwork));
        when(artwork.getArtistId()).thenReturn(artistId);
        when(artwork.getLifecycleState()).thenReturn(LifecycleState.DRAFT);

        assertThrows(DomainException.class, () ->
                artworkInquiryService.submitInquiry(
                        new ArtworkInquiryRequest(
                                artistId, artworkId, "Interested in this artwork."
                        )
                ));

        verifyNoInteractions(conversationService);
        verifyNoInteractions(messageService);
    }

    @Test
    void shouldRejectInquiryForModerationRestrictedArtwork() {
        UUID buyerId = UUID.randomUUID();
        UUID artistId = UUID.randomUUID();
        UUID artworkId = UUID.randomUUID();

        Artwork artwork = mock(Artwork.class);

        when(currentUserPort.requireCurrentUser())
                .thenReturn(activeBuyer(buyerId));
        when(userLookupPort.isEligibleArtist(artistId))
                .thenReturn(true);
        when(artworkRepository.findById(artworkId))
                .thenReturn(Optional.of(artwork));

        when(artwork.getArtistId()).thenReturn(artistId);
        when(artwork.isModerationRestricted()).thenReturn(true);

        DomainException exception = assertThrows(
                DomainException.class,
                () -> artworkInquiryService.submitInquiry(
                        new ArtworkInquiryRequest(
                                artistId,
                                artworkId,
                                "Interested in this artwork."
                        )
                )
        );

        assertTrue(exception.getMessage().contains("restricted by moderation"));

        verifyNoInteractions(conversationService);
        verifyNoInteractions(messageService);
}

    @Test
    void shouldRejectPrivateArtwork() {
        UUID buyerId = UUID.randomUUID();
        UUID artistId = UUID.randomUUID();
        UUID artworkId = UUID.randomUUID();

        Artwork artwork = mock(Artwork.class);

        when(currentUserPort.requireCurrentUser()).thenReturn(activeBuyer(buyerId));
        when(userLookupPort.isEligibleArtist(artistId)).thenReturn(true);
        when(artworkRepository.findById(artworkId)).thenReturn(Optional.of(artwork));
        when(artwork.getArtistId()).thenReturn(artistId);
        when(artwork.getLifecycleState()).thenReturn(LifecycleState.PUBLISHED);
        when(artwork.getVisibility()).thenReturn(Visibility.PRIVATE);

        assertThrows(DomainException.class, () ->
                artworkInquiryService.submitInquiry(
                        new ArtworkInquiryRequest(
                                artistId, artworkId, "Interested in this artwork."
                        )
                ));

        verifyNoInteractions(conversationService);
        verifyNoInteractions(messageService);
    }
}
