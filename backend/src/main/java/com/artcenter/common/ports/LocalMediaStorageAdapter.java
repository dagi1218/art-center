package com.artcenter.common.ports;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Local filesystem fallback adapter for artwork media during offline development.
 * Active when {@code artcenter.storage.provider=local} (the default).
 */
@Component
@ConditionalOnProperty(name = "artcenter.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalMediaStorageAdapter implements MediaStoragePort {

    private static final Logger log = LoggerFactory.getLogger(LocalMediaStorageAdapter.class);

    private final Path rootDir;

    public LocalMediaStorageAdapter(@Value("${artcenter.storage.local-dir:./uploads}") String localDir) {
        this.rootDir = Path.of(localDir).toAbsolutePath().normalize();
    }

    @Override
    public StoredMedia store(String folder, String filename, String contentType, byte[] bytes) {
        String safeName = UUID.randomUUID() + "-" + filename.replaceAll("[^a-zA-Z0-9._-]", "_");
        String objectKey = folder + "/" + safeName;
        Path target = resolveInsideRoot(objectKey);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
        } catch (IOException ex) {
            throw new MediaStorageException("Failed to persist media locally.", ex);
        }
        return new StoredMedia(objectKey, "/uploads/" + objectKey, bytes.length, contentType);
    }

    @Override
    public byte[] load(String objectKey) {
        Path target = resolveInsideRoot(objectKey);
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new MediaStorageException("Failed to read media locally.", ex);
        }
    }

    @Override
    public void delete(String objectKey) {
        Path target = rootDir.resolve(objectKey).normalize();
        if (!target.startsWith(rootDir)) {
            return;
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            log.warn("Local media cleanup failed for {}: {}", objectKey, ex.getMessage());
        }
    }

    private Path resolveInsideRoot(String objectKey) {
        Path target = rootDir.resolve(objectKey).normalize();
        if (!target.startsWith(rootDir)) {
            throw new IllegalArgumentException("Invalid storage path.");
        }
        return target;
    }
}