package com.artcenter.artwork.application;

import com.artcenter.common.exception.DomainException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;

/**
 * Validates uploaded artwork media (ART-37 / FR-AWK-005):
 * MIME allowlist (JPEG/PNG/WebP), size cap, and a real image check.
 * Rejections throw {@link DomainException} with a stable application code.
 */
@Component
public class MediaFileValidator {

    private static final Set<String> ALLOWED_MIME = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp"
    );
    private static final Set<String> ALLOWED_EXT = Set.of("jpg", "jpeg", "png", "webp");

    private final long maxFileBytes;

    public MediaFileValidator(@Value("${artcenter.storage.max-file-bytes:10485760}") long maxFileBytes) {
        this.maxFileBytes = maxFileBytes;
    }

    /**
     * @return the normalized MIME type (e.g. {@code image/png}) of the validated bytes.
     */
    public String validate(String filename, String contentType, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_MEDIA_CONTENT",
                    "The uploaded file is empty.");
        }
        if (bytes.length > maxFileBytes) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "MEDIA_TOO_LARGE",
                    "The uploaded file exceeds the maximum allowed size of "
                            + (maxFileBytes / (1024 * 1024)) + " MB.");
        }

        String normalized = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        boolean mimeAllowed = ALLOWED_MIME.contains(normalized);
        boolean extAllowed = hasAllowedExtension(filename);
        if (!mimeAllowed || !extAllowed) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_MEDIA_TYPE",
                    "Only JPEG, PNG and WebP images are supported.");
        }

        if (!decodesAsImage(bytes, normalized)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_MEDIA_CONTENT",
                    "The uploaded file is not a valid image.");
        }
        return normalized;
    }

    private static boolean hasAllowedExtension(String filename) {
        if (filename == null) {
            return false;
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return false;
        }
        return ALLOWED_EXT.contains(filename.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    private static boolean decodesAsImage(byte[] bytes, String mimeType) {
        if ("image/webp".equals(mimeType)) {
            return isWebp(bytes);
        }
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes)) != null;
        } catch (IOException ex) {
            return false;
        }
    }

    /** RIFF....WEBP container header. ImageIO has no built-in WebP reader. */
    private static boolean isWebp(byte[] bytes) {
        return bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
    }
}