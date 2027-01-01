package com.artcenter.artwork.application;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.ArtworkModerationPort;
import com.artcenter.communication.application.PlatformNotificationEvent;
import com.artcenter.communication.domain.NotificationCategory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class ArtworkModerationService implements ArtworkModerationPort {

    private final ArtworkRepository artworkRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ArtworkModerationService(
            ArtworkRepository artworkRepository,
            ApplicationEventPublisher eventPublisher
    ) {
        this.artworkRepository = artworkRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public void restrictArtwork(UUID artworkId, UUID reportId) {
        Artwork artwork = artworkRepository.findByIdForUpdate(artworkId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "ARTWORK_NOT_FOUND",
                        "The artwork associated with this report could not be found."
                ));

        artwork.restrictForModeration();
        artworkRepository.save(artwork);

        eventPublisher.publishEvent(new PlatformNotificationEvent(
                NotificationCategory.MODERATION,
                artwork.getArtistId(),
                "Artwork restricted after moderation review",
                "One of your artworks was restricted following a review of a community-guidelines report.",
                "MODERATION_ACTION",
                reportId.toString(),
                Instant.now()
        ));
    }
}