package com.artcenter.common.ports;

/**
 * Signals that the media storage provider failed (network, credentials, quota, missing object).
 * The message is safe to log but should not be shown to end users.
 */
public class MediaStorageException extends RuntimeException {

    public MediaStorageException(String message) {
        super(message);
    }

    public MediaStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}