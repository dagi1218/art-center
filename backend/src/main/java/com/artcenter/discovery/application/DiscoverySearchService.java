package com.artcenter.discovery.application;

import com.artcenter.artwork.application.ArtworkService;
import com.artcenter.artwork.application.PublicArtworkSearchResult;
import com.artcenter.common.exception.DomainException;
import com.artcenter.discovery.api.DiscoverySearchContentType;
import com.artcenter.discovery.api.DiscoverySearchItem;
import com.artcenter.discovery.api.DiscoverySearchPageResponse;
import com.artcenter.discovery.api.DiscoverySearchQuery;
import com.artcenter.identity.application.ArtistProfileSearchResult;
import com.artcenter.identity.application.ArtistProfileService;
import com.artcenter.identity.application.InstitutionSearchResult;
import com.artcenter.identity.application.InstitutionService;
import com.artcenter.identity.domain.InstitutionType;
import com.artcenter.exhibition.application.ExhibitionDiscoveryPort;
import com.artcenter.exhibition.application.ExhibitionSearchResult;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.PriorityQueue;
import java.util.function.Function;

@Service
public class DiscoverySearchService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_QUERY_LENGTH = 200;
    private static final int MAX_SNIPPET_LENGTH = 240;

    private final ArtworkService artworkService;
    private final ArtistProfileService artistProfileService;
    private final InstitutionService institutionService;
    private final ExhibitionDiscoveryPort exhibitionDiscovery;

    public DiscoverySearchService(
            ArtworkService artworkService,
            ArtistProfileService artistProfileService,
            InstitutionService institutionService,
            ExhibitionDiscoveryPort exhibitionDiscovery
    ) {
        this.artworkService = artworkService;
        this.artistProfileService = artistProfileService;
        this.institutionService = institutionService;
        this.exhibitionDiscovery = exhibitionDiscovery;
    }

    @Transactional(readOnly = true)
    public DiscoverySearchPageResponse search(
            String rawQuery,
            DiscoverySearchQuery rawCriteria,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size));
        SearchCriteria criteria = validateCriteria(rawCriteria);
        String query = normalizeQuery(rawQuery);

        if (query == null) {
            return new DiscoverySearchPageResponse(List.of(), safePage, safeSize, 0, 0);
        }

        List<SearchSource> sources = buildSources(criteria, query);
        List<Long> sourceCounts = sources.stream()
                .map(source -> source.search().apply(PageRequest.of(0, 1)).getTotalElements())
                .toList();
        long totalElements = sourceCounts.stream().mapToLong(Long::longValue).sum();
        long start = (long) safePage * safeSize;
        long end = start + safeSize;
        List<SearchHit> hits = new ArrayList<>(safeSize);

        if (criteria.sort() == SearchSort.NEWEST || criteria.sort() == SearchSort.OLDEST) {
            appendGloballySortedRange(sources, sourceCounts, start, end, safeSize, criteria.sort(), hits);
        } else {
            appendGroupedRange(sources, sourceCounts, start, end, safeSize, hits);
        }

        long pageCount = totalElements / safeSize + (totalElements % safeSize == 0 ? 0 : 1);
        int totalPages = (int) Math.min(Integer.MAX_VALUE, pageCount);
        return new DiscoverySearchPageResponse(
                hits.stream().map(SearchHit::item).toList(),
                safePage,
                safeSize,
                totalElements,
                totalPages
        );
    }

    private List<SearchSource> buildSources(SearchCriteria criteria, String query) {
        List<SearchSource> sources = new ArrayList<>();
        if (criteria.type() == SearchType.ALL || criteria.type() == SearchType.ARTWORKS) {
            sources.add(new SearchSource(pageable -> artworkService.searchPublic(
                            query,
                            criteria.medium(),
                            criteria.category(),
                            criteria.minPriceEtb(),
                            criteria.maxPriceEtb(),
                            criteria.availability(),
                            criteria.sort().name(),
                            pageable
                    )
                    .map(this::toSearchHit)));
        }
        if (criteria.type() == SearchType.ALL || criteria.type() == SearchType.ARTISTS) {
            sources.add(new SearchSource(pageable -> artistProfileService.searchPublic(
                            query,
                            criteria.location(),
                            criteria.sort().name(),
                            pageable
                    )
                    .map(this::toSearchHit)));
        }
        if (criteria.type() == SearchType.ALL || criteria.type() == SearchType.INSTITUTIONS) {
            sources.add(new SearchSource(pageable -> institutionService.searchPublic(
                            query,
                            criteria.institutionType(),
                            criteria.sort().name(),
                            pageable
                    )
                    .map(this::toSearchHit)));
        }
        if (criteria.type() == SearchType.ALL || criteria.type() == SearchType.EXHIBITIONS) {
            sources.add(new SearchSource(pageable -> exhibitionDiscovery.searchPublic(query,
                            criteria.sort().name(), pageable)
                    .map(this::toSearchHit)));
        }
        return sources;
    }

    private void appendGroupedRange(
            List<SearchSource> sources,
            List<Long> sourceCounts,
            long start,
            long end,
            int pageSize,
            List<SearchHit> output
    ) {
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
                        pageSize,
                        output
                );
            }
            sourceStart = sourceEnd;
        }
    }

    private void appendGloballySortedRange(
            List<SearchSource> sources,
            List<Long> sourceCounts,
            long start,
            long end,
            int pageSize,
            SearchSort sort,
            List<SearchHit> output
    ) {
        PriorityQueue<SourceCursor> queue = new PriorityQueue<>(
                (left, right) -> compareHits(left.current(), right.current(), sort)
        );
        for (int index = 0; index < sources.size(); index++) {
            if (sourceCounts.get(index) > 0) {
                queue.add(new SourceCursor(sources.get(index), pageSize));
            }
        }

        long resultIndex = 0;
        while (!queue.isEmpty() && resultIndex < end) {
            SourceCursor cursor = queue.remove();
            if (resultIndex >= start) {
                output.add(cursor.current());
            }
            resultIndex++;
            cursor.advance();
            if (cursor.hasCurrent()) {
                queue.add(cursor);
            }
        }
    }

    private int compareHits(SearchHit left, SearchHit right, SearchSort sort) {
        int dateComparison = left.sortDate().compareTo(right.sortDate());
        if (sort == SearchSort.NEWEST) {
            dateComparison = -dateComparison;
        }
        if (dateComparison != 0) {
            return dateComparison;
        }
        int typeComparison = left.item().contentType().compareTo(right.item().contentType());
        if (typeComparison != 0) {
            return typeComparison;
        }
        return left.item().id().compareTo(right.item().id());
    }

    private void appendSourceRange(
            SearchSource source,
            long sourceOffset,
            int count,
            int pageSize,
            List<SearchHit> output
    ) {
        int pageNumber = Math.toIntExact(sourceOffset / pageSize);
        int startIndex = (int) (sourceOffset % pageSize);
        Page<SearchHit> page = source.search().apply(PageRequest.of(pageNumber, pageSize));
        int available = Math.max(0, page.getContent().size() - startIndex);
        int firstCount = Math.min(count, available);
        if (firstCount > 0) {
            output.addAll(page.getContent().subList(startIndex, startIndex + firstCount));
        }

        int remaining = count - firstCount;
        if (remaining > 0) {
            Page<SearchHit> nextPage =
                    source.search().apply(PageRequest.of(Math.addExact(pageNumber, 1), pageSize));
            output.addAll(nextPage.getContent().subList(0, Math.min(remaining, nextPage.getContent().size())));
        }
    }

    private SearchHit toSearchHit(PublicArtworkSearchResult result) {
        return new SearchHit(
                new DiscoverySearchItem(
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
                ),
                result.createdAt(),
                result.updatedAt()
        );
    }

    private SearchHit toSearchHit(ArtistProfileSearchResult result) {
        return new SearchHit(
                new DiscoverySearchItem(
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
                ),
                result.createdAt(),
                result.updatedAt()
        );
    }

    private SearchHit toSearchHit(InstitutionSearchResult result) {
        return new SearchHit(
                new DiscoverySearchItem(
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
                ),
                result.createdAt(),
                result.updatedAt()
        );
    }

    private SearchHit toSearchHit(ExhibitionSearchResult result) {
        return new SearchHit(
                new DiscoverySearchItem(DiscoverySearchContentType.EXHIBITION, result.id(), result.title(),
                        result.format(), snippet(result.description()), null, null, null, null, null,
                        null, null, result.updatedAt()),
                result.createdAt(), result.updatedAt()
        );
    }

    private SearchCriteria validateCriteria(DiscoverySearchQuery raw) {
        DiscoverySearchQuery criteria = raw == null
                ? new DiscoverySearchQuery(null, null, null, null, null, null, null, null, null)
                : raw;
        SearchType requestedType = parseType(criteria.type());
        String medium = normalizeFilter(criteria.medium(), "medium");
        String category = normalizeFilter(criteria.category(), "category");
        String location = normalizeFilter(criteria.location(), "location");
        String availability = parseAvailability(criteria.availability());
        InstitutionType institutionType = parseInstitutionType(criteria.institutionType());
        BigDecimal minimum = criteria.minPriceEtb();
        BigDecimal maximum = criteria.maxPriceEtb();

        if ((minimum != null && minimum.compareTo(BigDecimal.ZERO) < 0)
                || (maximum != null && maximum.compareTo(BigDecimal.ZERO) < 0)) {
            throw invalidPrice("Price filters cannot be negative.");
        }
        if (minimum != null && maximum != null && minimum.compareTo(maximum) > 0) {
            throw invalidPrice("Minimum price cannot be greater than maximum price.");
        }

        List<SearchType> filterTypes = new ArrayList<>();
        if (medium != null || category != null || minimum != null || maximum != null || availability != null) {
            filterTypes.add(SearchType.ARTWORKS);
        }
        if (location != null) {
            filterTypes.add(SearchType.ARTISTS);
        }
        if (institutionType != null) {
            filterTypes.add(SearchType.INSTITUTIONS);
        }
        if (filterTypes.stream().distinct().count() > 1) {
            throw invalidFilter("Filters from different content types cannot be combined.");
        }

        SearchType inferredType = filterTypes.isEmpty() ? SearchType.ALL : filterTypes.get(0);
        if (requestedType != SearchType.ALL && inferredType != SearchType.ALL && requestedType != inferredType) {
            throw invalidFilter("A filter cannot be used with a different selected content type.");
        }
        SearchType effectiveType = requestedType == SearchType.ALL ? inferredType : requestedType;
        SearchSort sort = parseSort(criteria.sort());
        if ((sort == SearchSort.PRICE_ASC || sort == SearchSort.PRICE_DESC)
                && effectiveType != SearchType.ARTWORKS) {
            throw invalidSort("Price sorting requires artwork results.");
        }
        if (sort == SearchSort.CATEGORY_ASC
                && effectiveType != SearchType.ARTWORKS
                && effectiveType != SearchType.INSTITUTIONS) {
            throw invalidSort("Category sorting requires artwork or institution results.");
        }

        return new SearchCriteria(
                effectiveType,
                medium,
                category,
                minimum,
                maximum,
                availability,
                location,
                institutionType,
                sort
        );
    }

    private String normalizeFilter(String rawValue, String field) {
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }
        String value = rawValue.trim();
        if (value.chars().anyMatch(Character::isISOControl)) {
            throw invalidFilter(field + " cannot contain control characters.");
        }
        return value;
    }

    private String parseAvailability(String rawAvailability) {
        String value = normalizeFilter(rawAvailability, "availability");
        if (value == null) {
            return null;
        }
        return switch (value.toUpperCase(Locale.ROOT)) {
            case "AVAILABLE" -> "Available";
            case "IN AUCTION", "IN_AUCTION" -> "In auction";
            case "RESERVED" -> "Reserved";
            case "SOLD" -> "Sold";
            case "EXHIBITED" -> "Exhibited";
            default -> throw invalidFilter("Unsupported artwork availability value.");
        };
    }

    private InstitutionType parseInstitutionType(String rawInstitutionType) {
        String value = normalizeFilter(rawInstitutionType, "institutionType");
        if (value == null) {
            return null;
        }
        try {
            return InstitutionType.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw invalidFilter("Unsupported institution type.");
        }
    }

    private SearchSort parseSort(String rawSort) {
        String value = rawSort == null || rawSort.isBlank()
                ? "RELEVANCE"
                : rawSort.trim().toUpperCase(Locale.ROOT);
        try {
            return SearchSort.valueOf(value);
        } catch (IllegalArgumentException ex) {
            throw invalidSort("Unsupported search sort.");
        }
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
                    "Search type must be ALL, ARTWORKS, ARTISTS, INSTITUTIONS, or EXHIBITIONS."
            );
        }
    }

    private DomainException invalidFilter(String message) {
        return new DomainException(HttpStatus.BAD_REQUEST, "INVALID_SEARCH_FILTER", message);
    }

    private DomainException invalidPrice(String message) {
        return new DomainException(HttpStatus.BAD_REQUEST, "INVALID_SEARCH_PRICE", message);
    }

    private DomainException invalidSort(String message) {
        return new DomainException(HttpStatus.BAD_REQUEST, "INVALID_SEARCH_SORT", message);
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
        INSTITUTIONS,
        EXHIBITIONS
    }

    private enum SearchSort {
        RELEVANCE,
        NEWEST,
        OLDEST,
        PRICE_ASC,
        PRICE_DESC,
        CATEGORY_ASC
    }

    private record SearchCriteria(
            SearchType type,
            String medium,
            String category,
            BigDecimal minPriceEtb,
            BigDecimal maxPriceEtb,
            String availability,
            String location,
            InstitutionType institutionType,
            SearchSort sort
    ) {
    }

    private record SearchHit(DiscoverySearchItem item, Instant createdAt, Instant updatedAt) {
        private Instant sortDate() {
            return createdAt == null ? updatedAt : createdAt;
        }
    }

    private record SearchSource(Function<Pageable, Page<SearchHit>> search) {
    }

    private static final class SourceCursor {
        private final SearchSource source;
        private final int pageSize;
        private int pageNumber;
        private Page<SearchHit> page;
        private int itemIndex;

        private SourceCursor(SearchSource source, int pageSize) {
            this.source = source;
            this.pageSize = pageSize;
            this.page = source.search().apply(PageRequest.of(0, pageSize));
        }

        private SearchHit current() {
            return page.getContent().get(itemIndex);
        }

        private void advance() {
            itemIndex++;
            if (itemIndex >= page.getContent().size() && page.hasNext()) {
                pageNumber++;
                page = source.search().apply(PageRequest.of(pageNumber, pageSize));
                itemIndex = 0;
            }
        }

        private boolean hasCurrent() {
            return itemIndex < page.getContent().size();
        }
    }
}
