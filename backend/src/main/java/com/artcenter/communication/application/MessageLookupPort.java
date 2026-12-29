package com.artcenter.communication.application;

import com.artcenter.communication.domain.Message;

import java.util.Optional;
import java.util.UUID;

/**
 * Port for reading a direct message by id (e.g., moderation evidence) without cross-module repo imports.
 */
public interface MessageLookupPort {
    Optional<Message> findById(UUID messageId);
}
