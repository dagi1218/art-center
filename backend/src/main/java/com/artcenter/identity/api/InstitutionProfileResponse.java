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
        java.util.List<ProfessionalCredentialBadgeResponse> badges,
        boolean canManage,
        boolean canManageRepresentatives,
        UUID createdById,
        Instant createdAt,
        Instant updatedAt
) {
    public static InstitutionProfileResponse from(Institution institution, boolean canManage) {
        return from(institution, canManage, false);
    }

    public static InstitutionProfileResponse from(
            Institution institution,
            boolean canManage,
            boolean canManageRepresentatives
    ) {
        return new InstitutionProfileResponse(
                institution.getId(),
                institution.getName(),
                institution.getInstitutionType().name(),
                institution.getLocation(),
                institution.getDescription(),
                institution.getWebsiteUrl(),
                institution.getVerificationStatus().name(),
                institution.isVerified(),
                institution.isVerified()?java.util.List.of(new ProfessionalCredentialBadgeResponse(
                        "INSTITUTION","Verified Institution","VERIFIED",ProfessionalCredentialBadgeResponse.SCOPE)):java.util.List.of(),
                canManage,
                canManageRepresentatives,
                institution.getCreatedById(),
                institution.getCreatedAt(),
                institution.getUpdatedAt()
        );
    }
}
