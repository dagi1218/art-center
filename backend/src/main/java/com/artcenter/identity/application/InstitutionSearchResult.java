package com.artcenter.identity.application;

import com.artcenter.identity.domain.Institution;

import java.time.Instant;
import java.util.UUID;

public record InstitutionSearchResult(
        UUID id,
        String name,
        String institutionType,
        String location,
        String description,
        String verificationStatus,
        Instant createdAt,
        Instant updatedAt
) {
    public static InstitutionSearchResult from(Institution institution) {
        return new InstitutionSearchResult(
                institution.getId(),
                institution.getName(),
                institution.getInstitutionType().name(),
                institution.getLocation(),
                institution.getDescription(),
                institution.getVerificationStatus().name(),
                institution.getCreatedAt(),
                institution.getUpdatedAt()
        );
    }
}
