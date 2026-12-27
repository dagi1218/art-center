package com.artcenter.artwork.application;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.communication.application.PlatformNotificationEvent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ArtworkModerationServiceTest {

    @Mock
    private ArtworkRepository artworkRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private ArtworkModerationService artworkModerationService;

    private UUID artworkId;
    private Artwork artwork;

    @BeforeEach
    void setUp() {
        artworkId = UUID.randomUUID();

        // Replace this with your existing valid Artwork test fixture
        // if your constructor requires additional arguments.
        artwork = mock(Artwork.class);
    }

    @Test
    void shouldRestrictArtworkAndSaveIt() {
        UUID reportId = UUID.randomUUID();
        when(artworkRepository.findByIdForUpdate(artworkId))
                .thenReturn(Optional.of(artwork));

        artworkModerationService.restrictArtwork(artworkId, reportId);

        verify(artworkRepository).findByIdForUpdate(artworkId);
        verify(artwork).restrictForModeration();
        verify(artworkRepository).save(artwork);
        verify(eventPublisher).publishEvent(any(PlatformNotificationEvent.class));
    }

    @Test
    void shouldThrowWhenArtworkDoesNotExist() {
        UUID reportId = UUID.randomUUID();

        when(artworkRepository.findByIdForUpdate(artworkId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(
                () -> artworkModerationService.restrictArtwork(artworkId, reportId)
        ).isInstanceOf(DomainException.class);

        verify(artworkRepository).findByIdForUpdate(artworkId);
        verify(artworkRepository, never()).save(any());
        verifyNoInteractions(eventPublisher);
    }
}