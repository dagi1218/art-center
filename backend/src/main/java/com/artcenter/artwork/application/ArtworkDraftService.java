package com.artcenter.artwork.application;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Application service owning private artwork draft staging inside {@code com.artcenter.artwork}.
 */
@Service
@Transactional
public class ArtworkDraftService implements ArtworkDraftPort {

    private static final String DEFAULT_DRAFT_IMAGE = "/images/artworks/art-01.jpg";

    private final ArtworkRepository artworkRepository;

    public ArtworkDraftService(ArtworkRepository artworkRepository) {
        this.artworkRepository = artworkRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ArtworkDraftView> findPrivateDraftsByArtist(UUID artistId) {
        return artworkRepository
                .findByArtistIdAndLifecycleStateAndVisibilityOrderByUpdatedAtDesc(
                        artistId,
                        LifecycleState.DRAFT,
                        Visibility.PRIVATE
                )
                .stream()
                .map(ArtworkDraftView::from)
                .toList();
    }

    @Override
    public ArtworkDraftView createPrivateDraft(CreatePrivateDraftCommand command) {
        validateYearAndPrice(command.year(), command.priceEtb());
        String normalizedArtistName = requireText(command.artistName(), "Artist display name");
        String normalizedTitle = requireText(command.title(), "Artwork title");
        String normalizedMedium = requireText(command.medium(), "Artwork medium");
        String normalizedDimensions = requireText(command.dimensions(), "Artwork dimensions");
        String normalizedImageUrl = normalizeImageUrl(command.imageUrl());

        Artwork draft = Artwork.createPrivateDraft(
                UUID.randomUUID(),
                command.artistId(),
                normalizedArtistName,
                normalizedTitle,
                normalizedMedium,
                normalizedDimensions,
                command.year(),
                command.priceEtb(),
                trimOrNull(command.category()),
                trimOrNull(command.description()),
                normalizedImageUrl,
                command.authenticityConfirmed()
        );

        Artwork saved = artworkRepository.save(draft);
        return ArtworkDraftView.from(saved);
    }

    @Override
    public ArtworkDraftView updatePrivateDraft(UpdatePrivateDraftCommand command) {
        Artwork draft = requireOwnedPrivateDraft(command.draftId(), command.artistId());

        int year = command.year();
        BigDecimal priceEtb = command.priceEtb();
        validateYearAndPrice(year, priceEtb);

        String normalizedArtistName = requireText(command.artistName(), "Artist display name");
        String normalizedTitle = requireText(command.title(), "Artwork title");
        String normalizedMedium = requireText(command.medium(), "Artwork medium");
        String normalizedDimensions = requireText(command.dimensions(), "Artwork dimensions");
        String normalizedImageUrl = normalizeImageUrl(command.imageUrl());
        boolean authenticityConfirmed = command.authenticityConfirmed() != null
                ? command.authenticityConfirmed()
                : draft.isAuthenticityConfirmed();

        draft.updatePrivateDraft(
                normalizedArtistName,
                normalizedTitle,
                normalizedMedium,
                normalizedDimensions,
                year,
                priceEtb,
                trimOrNull(command.category()),
                trimOrNull(command.description()),
                normalizedImageUrl,
                authenticityConfirmed
        );

        Artwork saved = artworkRepository.save(draft);
        return ArtworkDraftView.from(saved);
    }

    @Override
    public void deletePrivateDraft(UUID draftId, UUID artistId) {
        Artwork draft = requireOwnedPrivateDraft(draftId, artistId);
        artworkRepository.delete(draft);
    }

    private Artwork requireOwnedPrivateDraft(UUID draftId, UUID artistId) {
        Artwork draft = artworkRepository.findById(draftId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "DRAFT_NOT_FOUND",
                        "Artwork draft was not found."
                ));

        if (!draft.getArtistId().equals(artistId)) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "DRAFT_FORBIDDEN",
                    "You do not have permission to access or modify another applicant's draft."
            );
        }

        draft.ensurePrivateDraftInvariant();
        return draft;
    }

    private void validateYearAndPrice(int year, BigDecimal priceEtb) {
        if (year < 1900 || year > 2100) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_ARTWORK_YEAR",
                    "Creation year must be between 1900 and 2100."
            );
        }
        if (priceEtb == null || priceEtb.compareTo(BigDecimal.ONE) < 0) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_ARTWORK_PRICE",
                    "Estimated price must be at least 1 ETB."
            );
        }
    }

    private String requireText(String value, String fieldLabel) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_ARTWORK_FIELD",
                    fieldLabel + " is required."
            );
        }
        return trimmed;
    }

    private String normalizeImageUrl(String rawUrl) {
        String trimmed = trimOrNull(rawUrl);
        if (trimmed == null) {
            return DEFAULT_DRAFT_IMAGE;
        }
        if (trimmed.startsWith("/")) {
            return trimmed;
        }
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_IMAGE_URL",
                    "Draft image URL must be a valid relative path or http(s) URL."
            );
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if ((!"http".equals(scheme) && !"https".equals(scheme))
                || uri.getHost() == null || uri.getHost().isBlank()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_IMAGE_URL",
                    "Draft image URL must start with http://, https://, or /."
            );
        }
        return trimmed;
    }

    private String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
