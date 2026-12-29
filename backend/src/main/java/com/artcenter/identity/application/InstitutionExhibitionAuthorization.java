package com.artcenter.identity.application;

import java.util.UUID;

/** Application facade for checking a representative's current exhibition permission. */
public interface InstitutionExhibitionAuthorization {
    void requireCanOrganizeExhibition(UUID institutionId, UUID actorId);
    boolean canOrganizeExhibition(UUID institutionId, UUID actorId);
}
