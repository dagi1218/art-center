package com.artcenter.common.ports;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Real round trip against your Cloudinary account. Skipped unless RUN_CLOUDINARY_LIVE_TEST=true,
 * so normal test runs never touch the network or your quota.
 */
@EnabledIfEnvironmentVariable(named = "RUN_CLOUDINARY_LIVE_TEST", matches = "true")
class CloudinaryLiveSmokeTest {

    @Test
    void uploadLoadDeleteRoundTripWorks() throws Exception {
        CloudinaryMediaStorageAdapter adapter = new CloudinaryMediaStorageAdapter(
                System.getenv("CLOUDINARY_CLOUD_NAME"),
                System.getenv("CLOUDINARY_API_KEY"),
                System.getenv("CLOUDINARY_API_SECRET"),
                "artcenter-livetest");

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", out);

        MediaStoragePort.StoredMedia stored =
                adapter.store("smoke", "smoke.png", "image/png", out.toByteArray());
        try {
            assertThat(stored.objectKey()).startsWith("artcenter-livetest/smoke/");
            assertThat(adapter.load(stored.objectKey())).startsWith(0x89, 0x50, 0x4E, 0x47);
        } finally {
            adapter.delete(stored.objectKey());
        }
    }
}