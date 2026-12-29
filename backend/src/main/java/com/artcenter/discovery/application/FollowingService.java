package com.artcenter.discovery.application;

import com.artcenter.artwork.application.ArtworkService;
import com.artcenter.exhibition.application.ExhibitionActivityPort;
import com.artcenter.exhibition.application.ExhibitionActivity;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.IntFunction;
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
    private final ExhibitionActivityPort exhibitionActivityPort;

    public FollowingService(
            CurrentUserPort currentUserPort,
            FollowingRelationshipRepository followingRepository,
            ProfessionalAccountLookupPort professionalAccountLookup,
            ArtworkService artworkService,
            ExhibitionActivityPort exhibitionActivityPort
    ) {
        this.currentUserPort = currentUserPort;
        this.followingRepository = followingRepository;
        this.professionalAccountLookup = professionalAccountLookup;
        this.artworkService = artworkService;
        this.exhibitionActivityPort = exhibitionActivityPort;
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
        Set<UUID> followedCuratorIds = followingRepository
                .findAllByFollowerIdAndAccountType(followerId, ProfessionalAccountType.CURATOR.name())
                .stream().map(FollowingRelationship::getAccountId).collect(Collectors.toSet());
        Set<UUID> followedInstitutionIds = followingRepository
                .findAllByFollowerIdAndAccountType(followerId, ProfessionalAccountType.INSTITUTION.name())
                .stream().map(FollowingRelationship::getAccountId).collect(Collectors.toSet());

        var pageable = PageRequest.of(0, size);
        FeedCursor artworks = new FeedCursor(index -> artworkService
                .findPublicActivityByArtistIds(eligibleArtistIds, PageRequest.of(index, size))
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
        FeedCursor exhibitions = new FeedCursor(index -> exhibitionActivityPort
                .findPublicActivity(followedCuratorIds, followedInstitutionIds, PageRequest.of(index, size))
                .map(this::toFeedItem));

        long total = artworks.totalElements + exhibitions.totalElements;
        long start = (long) page * size;
        long end = start + size;
        long position = 0;
        List<ActivityFeedItem> items = new ArrayList<>(size);
        while (position < end && (artworks.hasNext() || exhibitions.hasNext())) {
            FeedCursor selected;
            if (!artworks.hasNext()) selected = exhibitions;
            else if (!exhibitions.hasNext()) selected = artworks;
            else selected = compareActivity(artworks.current(), exhibitions.current()) <= 0 ? artworks : exhibitions;
            if (position >= start) items.add(selected.current());
            position++;
            selected.advance();
        }
        int totalPages = (int) ((total + size - 1) / size);
        return new ActivityFeedPageResponse(items, page, size, total, totalPages);
    }

    private ActivityFeedItem toFeedItem(ExhibitionActivity activity) {
        return new ActivityFeedItem(activity.activityType(), activity.organizerType(), activity.organizerId(),
                activity.organizerType().equals("CURATOR") ? "Curator" : "Institution", "EXHIBITION",
                activity.exhibitionId(), activity.title(), null, activity.occurredAt());
    }

    private int compareActivity(ActivityFeedItem left, ActivityFeedItem right) {
        int byTime = right.occurredAt().compareTo(left.occurredAt());
        return byTime != 0 ? byTime : left.targetId().compareTo(right.targetId());
    }

    private class FeedCursor {
        private final IntFunction<org.springframework.data.domain.Page<ActivityFeedItem>> fetcher;
        private org.springframework.data.domain.Page<ActivityFeedItem> currentPage;
        private int pageIndex;
        private int itemIndex;
        private final long totalElements;

        private FeedCursor(IntFunction<org.springframework.data.domain.Page<ActivityFeedItem>> fetcher) {
            this.fetcher = fetcher;
            this.currentPage = fetcher.apply(0);
            this.totalElements = currentPage.getTotalElements();
        }

        private boolean hasNext() {
            return currentPage != null && itemIndex < currentPage.getContent().size();
        }

        private ActivityFeedItem current() { return currentPage.getContent().get(itemIndex); }

        private void advance() {
            itemIndex++;
            if (itemIndex >= currentPage.getContent().size()
                    && (long) (pageIndex + 1) * currentPage.getSize() < totalElements) {
                pageIndex++;
                currentPage = fetcher.apply(pageIndex);
                itemIndex = 0;
            }
        }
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
