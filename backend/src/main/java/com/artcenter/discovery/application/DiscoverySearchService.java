package com.artcenter.discovery.application;

import com.artcenter.artwork.application.ArtworkService;
import com.artcenter.artwork.application.PublicArtworkSearchResult;
import com.artcenter.common.exception.DomainException;
import com.artcenter.discovery.api.DiscoverySearchContentType;
import com.artcenter.discovery.api.DiscoverySearchItem;
import com.artcenter.discovery.api.DiscoverySearchPageResponse;
import com.artcenter.identity.application.ArtistProfileSearchResult;
import com.artcenter.identity.application.ArtistProfileService;
import com.artcenter.identity.application.InstitutionSearchResult;
import com.artcenter.identity.application.InstitutionService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

@Service
public class DiscoverySearchService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_QUERY_LENGTH = 200;
    private static final int MAX_SNIPPET_LENGTH = 240;

    private final ArtworkService artworkService;
    private final ArtistProfileService artistProfileService;
    private final InstitutionService institutionService;

    public DiscoverySearchService(
            ArtworkService artworkService,
            ArtistProfileService artistProfileService,
            InstitutionService institutionService
    ) {
        this.artworkService = artworkService;
        this.artistProfileService = artistProfileService;
        this.institutionService = institutionService;
    }

    @Transactional(readOnly = true)
    public DiscoverySearchPageResponse search(String rawQuery, String rawType, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size));
        SearchType type = parseType(rawType);
        String query = normalizeQuery(rawQuery);

        if (query == null) {
            return new DiscoverySearchPageResponse(List.of(), safePage, safeSize, 0, 0);
        }

        List<SearchSource> sources = buildSources(type, query);
        List<Long> sourceCounts = sources.stream()
                .map(source -> source.search().apply(PageRequest.of(0, 1)).getTotalElements())
                .toList();
        long totalElements = sourceCounts.stream().mapToLong(Long::longValue).sum();
        long start = (long) safePage * safeSize;
        long end = start + safeSize;
        List<DiscoverySearchItem> items = new ArrayList<>(safeSize);

        long sourceStart = 0;
        for (int index = 0; index < sources.size(); index++) {
            long sourceEnd = sourceStart + sourceCounts.get(index);
            long overlapStart = Math.max(start, sourceStart);
            long overlapEnd = Math.min(end, sourceEnd);
            if (overlapStart < overlapEnd) {
                appendSourceRange(
                        sources.get(index),
                        overlapStart - sourceStart,
                        Math.toIntExact(overlapEnd - overlapStart),
                        safeSize,
                        items
                );
            }
            sourceStart = sourceEnd;
        }

        long pageCount = totalElements / safeSize + (totalElements % safeSize == 0 ? 0 : 1);
        int totalPages = (int) Math.min(Integer.MAX_VALUE, pageCount);
        return new DiscoverySearchPageResponse(items, safePage, safeSize, totalElements, totalPages);
    }

    private List<SearchSource> buildSources(SearchType type, String query) {
        List<SearchSource> sources = new ArrayList<>();
        if (type == SearchType.ALL || type == SearchType.ARTWORKS) {
            sources.add(new SearchSource(pageable -> artworkService.searchPublic(query, pageable)
                    .map(this::toSearchItem)));
        }
        if (type == SearchType.ALL || type == SearchType.ARTISTS) {
            sources.add(new SearchSource(pageable -> artistProfileService.searchPublic(query, pageable)
                    .map(this::toSearchItem)));
        }
        if (type == SearchType.ALL || type == SearchType.INSTITUTIONS) {
            sources.add(new SearchSource(pageable -> institutionService.searchPublic(query, pageable)
                    .map(this::toSearchItem)));
        }
        return sources;
    }

    private void appendSourceRange(
            SearchSource source,
            long sourceOffset,
            int count,
            int pageSize,
            List<DiscoverySearchItem> output
    ) {
        int pageNumber = Math.toIntExact(sourceOffset / pageSize);
        int startIndex = (int) (sourceOffset % pageSize);
        Page<DiscoverySearchItem> page = source.search().apply(PageRequest.of(pageNumber, pageSize));
        int available = Math.max(0, page.getContent().size() - startIndex);
        int firstCount = Math.min(count, available);
        if (firstCount > 0) {
            output.addAll(page.getContent().subList(startIndex, startIndex + firstCount));
        }

        int remaining = count - firstCount;
        if (remaining > 0) {
            Page<DiscoverySearchItem> nextPage =
                    source.search().apply(PageRequest.of(Math.addExact(pageNumber, 1), pageSize));
            output.addAll(nextPage.getContent().subList(0, Math.min(remaining, nextPage.getContent().size())));
        }
    }

    private DiscoverySearchItem toSearchItem(PublicArtworkSearchResult result) {
        return new DiscoverySearchItem(
                DiscoverySearchContentType.ARTWORK,
                result.id(),
                result.title(),
                result.artistName(),
                snippet(result.description()),
                result.imageUrl(),
                null,
                result.medium(),
                result.category(),
                result.priceEtb(),
                null,
                null,
                result.updatedAt()
        );
    }

    private DiscoverySearchItem toSearchItem(ArtistProfileSearchResult result) {
        return new DiscoverySearchItem(
                DiscoverySearchContentType.ARTIST,
                result.id(),
                result.displayName(),
                result.primaryMedium(),
                snippet(firstNonBlank(result.bio(), result.headline())),
                null,
                result.location(),
                result.primaryMedium(),
                null,
                null,
                null,
                null,
                result.updatedAt()
        );
    }

    private DiscoverySearchItem toSearchItem(InstitutionSearchResult result) {
        return new DiscoverySearchItem(
                DiscoverySearchContentType.INSTITUTION,
                result.id(),
                result.name(),
                result.institutionType(),
                snippet(result.description()),
                null,
                result.location(),
                null,
                null,
                null,
                result.institutionType(),
                result.verificationStatus(),
                result.updatedAt()
        );
    }

    private String normalizeQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return null;
        }

        String query = rawQuery.trim();
        if (query.length() > MAX_QUERY_LENGTH || query.chars().anyMatch(Character::isISOControl)) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_SEARCH_QUERY",
                    "Search query must be at most 200 characters and contain no control characters."
            );
        }
        return query.toLowerCase(Locale.ROOT);
    }

    private SearchType parseType(String rawType) {
        try {
            return SearchType.valueOf(rawType == null ? "ALL" : rawType.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_SEARCH_TYPE",
                    "Search type must be ALL, ARTWORKS, ARTISTS, or INSTITUTIONS."
            );
        }
    }

    private String snippet(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return null;
        }
        String text = rawText.strip();
        if (text.length() <= MAX_SNIPPET_LENGTH) {
            return text;
        }
        return text.substring(0, MAX_SNIPPET_LENGTH - 3).stripTrailing() + "...";
    }

    private String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        return second;
    }

    private enum SearchType {
        ALL,
        ARTWORKS,
        ARTISTS,
        INSTITUTIONS
    }

    private record SearchSource(Function<Pageable, Page<DiscoverySearchItem>> search) {
    }
}
