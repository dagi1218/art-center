package com.artcenter.common.ports;

import java.util.UUID;

/**
 * Implemented by each owning module to confirm whether a moderation report target exists
 * without cross-module repository imports in trust.
 */
public interface ReportTargetExistencePort {
    String supportedTargetType();

    boolean exists(UUID targetId);
}
