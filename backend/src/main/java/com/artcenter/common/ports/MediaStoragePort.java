package com.artcenter.common.ports;

/**
 * Abstraction over external object/media storage (ART-105: Cloudinary vs. local dev).
 */
public interface MediaStoragePort {

    /** Stores the bytes under the folder. Throws {@link MediaStorageException} if the provider fails. */
    StoredMedia store(String folder, String filename, String contentType, byte[] bytes);

    /** Reads previously stored bytes. Throws {@link MediaStorageException} if missing or the provider fails. */
    byte[] load(String objectKey);

    /** Best-effort cleanup. Never throws; failures are logged with the object key. */
    void delete(String objectKey);

    /** {@code url} is provider-internal and must never be exposed to clients. */
    record StoredMedia(String objectKey, String url, long sizeBytes, String contentType) {
    }
}