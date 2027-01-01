package com.artcenter.identity.api;

import com.artcenter.identity.domain.InstitutionRepresentative;

import java.time.Instant;
import java.util.UUID;

public record InstitutionRepresentativeResponse(
        UUID institutionId,
        UUID userId,
        String permissionScope,
        String status,
        UUID assignedById,
        Instant assignedAt
) {
    public static InstitutionRepresentativeResponse from(InstitutionRepresentative representative) {
        return new InstitutionRepresentativeResponse(
                representative.getInstitutionId(),
                representative.getUserId(),
                representative.getPermissionScope().name(),
                representative.getStatus(),
                representative.getAssignedById(),
                representative.getAssignedAt()
        );
    }
}
