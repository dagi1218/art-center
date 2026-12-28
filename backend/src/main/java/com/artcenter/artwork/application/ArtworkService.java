package com.artcenter.artwork.application;

import com.artcenter.artwork.api.ArtworkResponse;
import com.artcenter.artwork.api.CreateArtworkRequest;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.ArtistDisplayNamePort;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Creates draft artworks for approved artists (ART-3, FR-AWK-001).
 */
@Service
@Transactional
public class ArtworkService {

    private static final String DEFAULT_DRAFT_IMAGE = "/images/artworks/art-01.jpg";
    private static final int ARTIST_NAME_MAX = 120;

    private final ArtworkRepository artworkRepository;
    private final CurrentUserPort currentUserPort;
    private final ArtistDisplayNamePort artistDisplayNamePort;

    public ArtworkService(
            ArtworkRepository artworkRepository,
            CurrentUserPort currentUserPort,
            ArtistDisplayNamePort artistDisplayNamePort
    ) {
        this.artworkRepository = artworkRepository;
        this.currentUserPort = currentUserPort;
        this.artistDisplayNamePort = artistDisplayNamePort;
    }

    public ArtworkResponse createDraft(CreateArtworkRequest request) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        if (!user.hasRole("ARTIST")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ARTIST_APPROVAL_REQUIRED",
                    "Only approved artists can create artworks."
            );
        }

        if (request.creationDate() != null && request.creationDate().getYear() != request.year()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_ARTWORK_DATE",
                    "Creation date must fall within the given year."
            );
        }

        Set<String> tags = request.tags() == null
                ? Set.of()
                : request.tags().stream()
                        .map(tag -> tag.trim().toLowerCase(Locale.ROOT))
                        .collect(Collectors.toCollection(LinkedHashSet::new));

        String imageUrl = trimOrNull(request.imageUrl());

        Artwork draft = Artwork.createDraft(
                UUID.randomUUID(),
                user.id(),
                resolveArtistName(user),
                request.title().trim(),
                request.medium().trim(),
                request.dimensions().trim(),
                request.year(),
                request.creationDate(),
                request.priceEtb(),
                trimOrNull(request.category()),
                trimOrNull(request.description()),
                imageUrl == null ? DEFAULT_DRAFT_IMAGE : imageUrl,
                Boolean.TRUE.equals(request.authenticityConfirmed()),
                tags
        );

        return ArtworkResponse.from(artworkRepository.save(draft));
    }

    @Transactional(readOnly = true)
    public Page<PublicArtworkSearchResult> searchPublic(String query, Pageable pageable) {
        return searchPublic(query, null, null, null, null, null, "RELEVANCE", pageable);
    }

    @Transactional(readOnly = true)
    public Page<PublicArtworkSearchResult> searchPublic(
            String query,
            String medium,
            String category,
            BigDecimal minPriceEtb,
            BigDecimal maxPriceEtb,
            String availability,
            String sortOrder,
            Pageable pageable
    ) {
        return artworkRepository.searchPublic(
                query,
                medium,
                category,
                minPriceEtb,
                maxPriceEtb,
                availability,
                sortOrder,
                pageable
        ).map(PublicArtworkSearchResult::from);
    }

    @Transactional(readOnly = true)
    public Page<PublicArtworkActivityResult> findPublicActivityByArtistIds(Set<UUID> artistIds, Pageable pageable) {
        if (artistIds == null || artistIds.isEmpty()) {
            return Page.empty(pageable);
        }
        return artworkRepository.findEligiblePublicActivityByArtistIdIn(artistIds, pageable)
                .map(PublicArtworkActivityResult::from);
    }

    private String resolveArtistName(AuthenticatedUserSummary user) {
        String name = artistDisplayNamePort.findApprovedDisplayName(user.id())
                .map(String::trim)
                .filter(n -> !n.isEmpty())
                .orElseGet(() -> emailPrefix(user.email()));
        return name.length() > ARTIST_NAME_MAX ? name.substring(0, ARTIST_NAME_MAX) : name;
    }

    private String emailPrefix(String email) {
        return email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
    }

    private String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}