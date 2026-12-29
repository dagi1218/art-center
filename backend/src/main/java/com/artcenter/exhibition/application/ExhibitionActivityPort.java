package com.artcenter.exhibition.application;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Set;
import java.util.UUID;

public interface ExhibitionActivityPort {
    Page<ExhibitionActivity> findPublicActivity(Set<UUID> followedCuratorIds,
                                                Set<UUID> followedInstitutionIds,
                                                Pageable pageable);
}
