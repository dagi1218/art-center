package com.artcenter.identity.api;

import com.artcenter.identity.domain.Institution;

import java.time.Instant;
import java.util.UUID;

/**
 * Institutional profile representation (ART-67, FR-GOV-003).
 */
public record InstitutionProfileResponse(
        UUID id,
        String name,
        String institutionType,
        String location,
        String description,
        String websiteUrl,
        String verificationStatus,
        boolean verifiedPrivilegesEnabled,
        boolean canManage,
        UUID createdById,
        Instant createdAt,
        Instant updatedAt
) {
    public static InstitutionProfileResponse from(Institution institution, boolean canManage) {
        return new InstitutionProfileResponse(
                institution.getId(),
                institution.getName(),
                institution.getInstitutionType().name(),
                institution.getLocation(),
                institution.getDescription(),
                institution.getWebsiteUrl(),
                institution.getVerificationStatus().name(),
                institution.isVerified(),
                canManage,
                institution.getCreatedById(),
                institution.getCreatedAt(),
                institution.getUpdatedAt()
        );
    }
}
