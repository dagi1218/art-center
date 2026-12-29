package com.artcenter.discovery.api;

import com.artcenter.common.exception.DomainException;
import com.artcenter.discovery.application.DiscoverySearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/v1/discovery/search")
@Tag(name = "Discovery", description = "Public catalog, artist, institution, and exhibition search")
public class DiscoverySearchController {

    private final DiscoverySearchService searchService;

    public DiscoverySearchController(DiscoverySearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping
    @Operation(summary = "Search public artworks, artist profiles, institutions, and exhibitions")
    public DiscoverySearchPageResponse search(
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(name = "type", defaultValue = "ALL") String type,
            @RequestParam(name = "page", defaultValue = "0") String page,
            @RequestParam(name = "size", defaultValue = "20") String size,
            @RequestParam(name = "medium", required = false) String medium,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "minPriceEtb", required = false) BigDecimal minPriceEtb,
            @RequestParam(name = "maxPriceEtb", required = false) BigDecimal maxPriceEtb,
            @RequestParam(name = "availability", required = false) String availability,
            @RequestParam(name = "location", required = false) String location,
            @RequestParam(name = "institutionType", required = false) String institutionType,
            @RequestParam(name = "sort", required = false) String sort
    ) {
        return searchService.search(
                query,
                new DiscoverySearchQuery(
                        type,
                        medium,
                        category,
                        minPriceEtb,
                        maxPriceEtb,
                        availability,
                        location,
                        institutionType,
                        sort
                ),
                parsePaginationValue(page),
                parsePaginationValue(size)
        );
    }

    private int parsePaginationValue(String rawValue) {
        try {
            return Integer.parseInt(rawValue);
        } catch (NumberFormatException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_SEARCH_PAGINATION",
                    "Page and size must be integer values."
            );
        }
    }
}
