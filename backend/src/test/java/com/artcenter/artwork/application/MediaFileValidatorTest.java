package com.artcenter.artwork.application;

import com.artcenter.common.exception.DomainException;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MediaFileValidatorTest {

    private final MediaFileValidator validator = new MediaFileValidator(1024 * 1024);

    private static byte[] pngBytes() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    private static byte[] webpHeaderBytes() {
        // Minimal RIFF....WEBP container prefix (validator only checks the magic header).
        return new byte[]{'R','I','F','F', 0,0,0,0, 'W','E','B','P', 0,0,0,0};
    }

    @Test
    void acceptsPngWithMatchingMimeAndExtension() throws IOException {
        String mime = validator.validate("photo.png", "image/png", pngBytes());
        assertThat(mime).isEqualTo("image/png");
    }

    @Test
    void acceptsWebpByMagicHeader() {
        String mime = validator.validate("photo.webp", "image/webp", webpHeaderBytes());
        assertThat(mime).isEqualTo("image/webp");
    }

    @Test
    void acceptsUppercaseMimeAndExtension() throws IOException {
        assertThat(validator.validate("PHOTO.PNG", "IMAGE/PNG", pngBytes())).isEqualTo("image/png");
    }

    @Test
    void rejectsEmptyBytes() {
        assertThatThrownBy(() -> validator.validate("a.png", "image/png", new byte[0]))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("INVALID_MEDIA_CONTENT"));
    }

    @Test
    void rejectsNullBytes() {
        assertThatThrownBy(() -> validator.validate("a.png", "image/png", null))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("INVALID_MEDIA_CONTENT"));
    }

    @Test
    void rejectsOversizePayload() {
        byte[] tooBig = new byte[(1024 * 1024) + 1];
        assertThatThrownBy(() -> validator.validate("a.png", "image/png", tooBig))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("MEDIA_TOO_LARGE"));
    }

    @Test
    void rejectsDisallowedMime() throws IOException {
        assertThatThrownBy(() -> validator.validate("a.gif", "image/gif", pngBytes()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("INVALID_MEDIA_TYPE"));
    }

    @Test
    void rejectsDisallowedExtensionEvenWithAllowedMime() throws IOException {
        assertThatThrownBy(() -> validator.validate("a.exe", "image/png", pngBytes()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("INVALID_MEDIA_TYPE"));
    }

    @Test
    void rejectsCorruptPngBytes() {
        byte[] junk = "not an image".getBytes();
        assertThatThrownBy(() -> validator.validate("a.png", "image/png", junk))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("INVALID_MEDIA_CONTENT"));
    }

    @Test
    void rejectsNonWebpBytesClaimingWebp() {
        byte[] junk = "RIFF0000NOPE".getBytes();
        assertThatThrownBy(() -> validator.validate("a.webp", "image/webp", junk))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("INVALID_MEDIA_CONTENT"));
    }
}