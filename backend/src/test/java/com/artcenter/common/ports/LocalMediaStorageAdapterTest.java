package com.artcenter.common.ports;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalMediaStorageAdapterTest {

    @TempDir
    Path tempDir;

    private LocalMediaStorageAdapter adapter() {
        return new LocalMediaStorageAdapter(tempDir.toString());
    }

    @Test
    void storeThenLoadReturnsSameBytes() {
        MediaStoragePort.StoredMedia stored =
                adapter().store("artworks/abc", "photo.png", "image/png", new byte[]{1, 2, 3, 4});

        assertThat(stored.objectKey()).startsWith("artworks/abc/");
        assertThat(stored.sizeBytes()).isEqualTo(4);
        assertThat(adapter().load(stored.objectKey())).containsExactly(1, 2, 3, 4);
    }

    @Test
    void filenameIsSanitizedAndStaysInsideRoot() {
        MediaStoragePort.StoredMedia stored =
                adapter().store("artworks/abc", "../../evil name.png", "image/png", new byte[]{1});

        Path written = tempDir.resolve(stored.objectKey()).normalize();
        assertThat(written).startsWith(tempDir.toAbsolutePath().normalize());
        assertThat(Files.exists(written)).isTrue();
    }

    @Test
    void unsafeFolderIsRejected() {
        assertThatThrownBy(() -> adapter().store("../outside", "a.png", "image/png", new byte[]{1}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void loadOfMissingObjectFailsWithMediaStorageException() {
        assertThatThrownBy(() -> adapter().load("artworks/abc/missing.png"))
                .isInstanceOf(MediaStorageException.class);
    }

    @Test
    void loadRejectsPathTraversal() {
        assertThatThrownBy(() -> adapter().load("../secret.txt"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deleteRemovesFileAndIsSilentWhenMissing() {
        MediaStoragePort.StoredMedia stored =
                adapter().store("artworks/abc", "photo.png", "image/png", new byte[]{1});

        adapter().delete(stored.objectKey());

        assertThat(Files.exists(tempDir.resolve(stored.objectKey()))).isFalse();
        assertThatCode(() -> adapter().delete(stored.objectKey())).doesNotThrowAnyException();
    }
}