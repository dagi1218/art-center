package com.artcenter.exhibition.application;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ExhibitionDiscoveryPort {
    Page<ExhibitionSearchResult> searchPublic(String query, String sort, Pageable pageable);
}
