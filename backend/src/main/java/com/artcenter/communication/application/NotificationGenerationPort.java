package com.artcenter.communication.application;

import java.util.Optional;
import java.util.UUID;

/**
 * Port for generating persistent notifications across platform subsystems (ART-92).
 */
public interface NotificationGenerationPort {
    Optional<UUID> generate(GenerateNotificationCommand command);
}
