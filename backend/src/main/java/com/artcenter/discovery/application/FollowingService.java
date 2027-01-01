package com.artcenter.discovery.application;

import com.artcenter.artwork.application.ArtworkService;
import com.artcenter.common.exception.DomainException;
import com.artcenter.discovery.domain.FollowingRelationship;
import com.artcenter.discovery.infrastructure.FollowingRelationshipRepository;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.application.ProfessionalAccountLookupPort;
import com.artcenter.identity.application.ProfessionalAccountType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class FollowingService {

    private static final int MAX_PAGE_SIZE = 100;

    private final CurrentUserPort currentUserPort;
    private final FollowingRelationshipRepository followingRepository;
    private final ProfessionalAccountLookupPort professionalAccountLookup;
    private final ArtworkService artworkService;

    public FollowingService(
            CurrentUserPort currentUserPort,
            FollowingRelationshipRepository followingRepository,
            ProfessionalAccountLookupPort professionalAccountLookup,
            ArtworkService artworkService
    ) {
        this.currentUserPort = currentUserPort;
        this.followingRepository = followingRepository;
        this.professionalAccountLookup = professionalAccountLookup;
        this.artworkService = artworkService;
    }

    @Transactional
    public FollowingItem follow(String rawAccountType, UUID accountId) {
        ProfessionalAccountType accountType = parseAccountType(rawAccountType);
        UUID followerId = currentUserPort.requireCurrentUser().id();
        if (accountType != ProfessionalAccountType.INSTITUTION && followerId.equals(accountId)) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "SELF_FOLLOW_NOT_ALLOWED",
                    "Users cannot follow their own professional account."
            );
        }
        if (accountId == null || professionalAccountLookup.findPublicAccount(accountType, accountId).isEmpty()) {
            throw new DomainException(
                    HttpStatus.NOT_FOUND,
                    "PROFESSIONAL_ACCOUNT_NOT_FOUND",
                    "No eligible public professional account was found."
            );
        }

        FollowingRelationship relationship = followingRepository
                .findByFollowerIdAndAccountTypeAndAccountId(followerId, accountType.name(), accountId)
                .orElseGet(() -> followingRepository.save(new FollowingRelationship(
                        UUID.randomUUID(), followerId, accountType, accountId
                )));
        return FollowingItem.from(relationship);
    }

    @Transactional
    public void unfollow(String rawAccountType, UUID accountId) {
        ProfessionalAccountType accountType = parseAccountType(rawAccountType);
        UUID followerId = currentUserPort.requireCurrentUser().id();
        followingRepository.findByFollowerIdAndAccountTypeAndAccountId(
                followerId, accountType.name(), accountId
        ).ifPresent(followingRepository::delete);
    }

    @Transactional(readOnly = true)
    public FollowingPageResponse listFollowing(int page, int size) {
        validatePagination(page, size);
        Page<FollowingItem> result = followingRepository
                .findAllByFollowerIdOrderByCreatedAtDescIdAsc(
                        currentUserPort.requireCurrentUser().id(),
                        PageRequest.of(page, size)
                )
                .map(FollowingItem::from);
        return FollowingPageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public ActivityFeedPageResponse getFeed(int page, int size) {
        validatePagination(page, size);
        UUID followerId = currentUserPort.requireCurrentUser().id();
        Set<UUID> followedArtistIds = followingRepository
                .findAllByFollowerIdAndAccountType(followerId, ProfessionalAccountType.ARTIST.name())
                .stream()
                .map(FollowingRelationship::getAccountId)
                .collect(Collectors.toSet());
        Set<UUID> eligibleArtistIds = professionalAccountLookup.findPublicAccountIds(
                ProfessionalAccountType.ARTIST, followedArtistIds
        );
        return ActivityFeedPageResponse.from(artworkService
                .findPublicActivityByArtistIds(eligibleArtistIds, PageRequest.of(page, size))
                .map(artwork -> new ActivityFeedItem(
                        "ARTWORK_PUBLISHED",
                        "ARTIST",
                        artwork.artistId(),
                        artwork.artistName(),
                        "ARTWORK",
                        artwork.artworkId(),
                        artwork.title(),
                        artwork.imageUrl(),
                        artwork.occurredAt()
                )));
    }

    private ProfessionalAccountType parseAccountType(String rawAccountType) {
        if (rawAccountType != null) {
            try {
                return ProfessionalAccountType.valueOf(rawAccountType.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // Convert unsupported account types to the API's stable validation error.
            }
        }
        throw new DomainException(
                HttpStatus.BAD_REQUEST,
                "UNSUPPORTED_ACCOUNT_TYPE",
                "Supported account types are ARTIST, CURATOR, and INSTITUTION."
        );
    }

    private void validatePagination(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PAGINATION",
                    "Page must be zero or greater and size must be between 1 and 100."
            );
        }
    }
}
