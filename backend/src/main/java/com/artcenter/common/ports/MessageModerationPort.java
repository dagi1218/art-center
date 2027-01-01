package com.artcenter.common.ports;

import java.util.UUID;

public interface MessageModerationPort {
    void hideMessage(UUID messageId, UUID reportId);
}