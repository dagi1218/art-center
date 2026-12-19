package com.artcenter.common.ports;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Cloudinary adapter for artwork media (ART-105). Active when {@code artcenter.storage.provider=cloudinary}.
 * Every asset is uploaded with the {@code authenticated} delivery type, so it is unreachable without a signed
 * URL. Signed URLs are generated and used only inside the backend and are never handed to clients.
 */
@Component
@ConditionalOnProperty(name = "artcenter.storage.provider", havingValue = "cloudinary")
public class CloudinaryMediaStorageAdapter implements MediaStoragePort {

    private static final Logger log = LoggerFactory.getLogger(CloudinaryMediaStorageAdapter.class);
    private static final String RESOURCE_TYPE = "image";
    private static final String DELIVERY_TYPE = "authenticated";

    private final Cloudinary cloudinary;
    private final String folderPrefix;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Autowired
    public CloudinaryMediaStorageAdapter(
            @Value("${artcenter.storage.cloudinary.cloud-name:}") String cloudName,
            @Value("${artcenter.storage.cloudinary.api-key:}") String apiKey,
            @Value("${artcenter.storage.cloudinary.api-secret:}") String apiSecret,
            @Value("${artcenter.storage.cloudinary.folder-prefix:artcenter}") String folderPrefix
    ) {
        this(buildClient(cloudName, apiKey, apiSecret), folderPrefix);
    }

    CloudinaryMediaStorageAdapter(Cloudinary cloudinary, String folderPrefix) {
        this.cloudinary = cloudinary;
        this.folderPrefix = (folderPrefix == null || folderPrefix.isBlank())
                ? "artcenter"
                : folderPrefix.trim().replaceAll("^/+|/+$", "");
    }

    @Override
    public StoredMedia store(String folder, String filename, String contentType, byte[] bytes) {
        if (folder == null || !folder.matches("[A-Za-z0-9/_-]+")) {
            throw new IllegalArgumentException("Invalid storage folder.");
        }
        String publicId = folderPrefix + "/" + folder + "/" + UUID.randomUUID();

        Map<?, ?> result;
        try {
            result = cloudinary.uploader().upload(bytes, ObjectUtils.asMap(
                    "public_id", publicId,
                    "resource_type", RESOURCE_TYPE,
                    "type", DELIVERY_TYPE));
        } catch (IOException | RuntimeException ex) {
            log.warn("Cloudinary upload failed: {}", ex.getMessage());
            throw new MediaStorageException("Cloudinary upload failed.", ex);
        }

        Object confirmedId = result == null ? null : result.get("public_id");
        if (confirmedId == null) {
            throw new MediaStorageException("Cloudinary did not confirm the upload.");
        }
        return new StoredMedia(
                confirmedId.toString(),
                Objects.toString(result.get("secure_url"), ""),
                bytes.length,
                contentType
        );
    }

    @Override
    public byte[] load(String objectKey) {
        return fetch(signedUrl(objectKey));
    }

    @Override
    public void delete(String objectKey) {
        try {
            cloudinary.uploader().destroy(objectKey, ObjectUtils.asMap(
                    "resource_type", RESOURCE_TYPE,
                    "type", DELIVERY_TYPE,
                    "invalidate", true));
        } catch (IOException | RuntimeException ex) {
            log.warn("Cloudinary cleanup failed for {}: {}", objectKey, ex.getMessage());
        }
    }

    String signedUrl(String objectKey) {
        return cloudinary.url()
                .resourceType(RESOURCE_TYPE)
                .type(DELIVERY_TYPE)
                .signed(true)
                .secure(true)
                .generate(objectKey);
    }

    byte[] fetch(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .GET()
                    .build();
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new MediaStorageException(
                        "Cloudinary returned HTTP " + response.statusCode() + " while reading media.");
            }
            return response.body();
        } catch (IOException ex) {
            throw new MediaStorageException("Failed to read media from Cloudinary.", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new MediaStorageException("Interrupted while reading media from Cloudinary.", ex);
        }
    }

    private static Cloudinary buildClient(String cloudName, String apiKey, String apiSecret) {
        if (isBlank(cloudName) || isBlank(apiKey) || isBlank(apiSecret)) {
            throw new IllegalStateException(
                    "Cloudinary storage is enabled (artcenter.storage.provider=cloudinary) but "
                            + "CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY and CLOUDINARY_API_SECRET are not all set.");
        }
        return new Cloudinary(ObjectUtils.asMap(
                "cloud_name", cloudName.trim(),
                "api_key", apiKey.trim(),
                "api_secret", apiSecret.trim(),
                "secure", true));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}