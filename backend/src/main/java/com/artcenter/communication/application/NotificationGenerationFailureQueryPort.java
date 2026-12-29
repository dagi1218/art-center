package com.artcenter.communication.application;

import com.artcenter.communication.domain.NotificationGenerationFailure;

import java.util.List;

/**
 * Port exposing recent notification generation failures to the admin module
 * without cross-module repository imports.
 */
public interface NotificationGenerationFailureQueryPort {
    List<NotificationGenerationFailure> findTop100Recent();
}
