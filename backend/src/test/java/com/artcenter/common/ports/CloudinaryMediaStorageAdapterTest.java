package com.artcenter.common.ports;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings({"rawtypes", "unchecked"})
class CloudinaryMediaStorageAdapterTest {

    @Mock
    private Cloudinary cloudinary;

    @Mock
    private Uploader uploader;

    @Captor
    private ArgumentCaptor<Map> optionsCaptor;

    private CloudinaryMediaStorageAdapter adapter() {
        return new CloudinaryMediaStorageAdapter(cloudinary, "artcenter-test");
    }

    @Test
    void storeUploadsAsAuthenticatedImageUnderPrefixedFolder() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.upload(any(), any(Map.class))).thenAnswer(inv -> Map.of(
                "public_id", ((Map) inv.getArgument(1)).get("public_id"),
                "secure_url", "https://res.cloudinary.com/example"));

        MediaStoragePort.StoredMedia stored =
                adapter().store("artworks/abc", "a.png", "image/png", new byte[]{1, 2, 3});

        verify(uploader).upload(any(), optionsCaptor.capture());
        Map options = optionsCaptor.getValue();
        assertThat(options.get("type")).isEqualTo("authenticated");
        assertThat(options.get("resource_type")).isEqualTo("image");
        assertThat((String) options.get("public_id")).startsWith("artcenter-test/artworks/abc/");
        assertThat(stored.objectKey()).isEqualTo(options.get("public_id"));
        assertThat(stored.sizeBytes()).isEqualTo(3);
        assertThat(stored.contentType()).isEqualTo("image/png");
    }

    @Test
    void storeWrapsIoFailureAsMediaStorageException() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.upload(any(), any(Map.class))).thenThrow(new IOException("network down"));

        assertThatThrownBy(() -> adapter().store("artworks/abc", "a.png", "image/png", new byte[]{1}))
                .isInstanceOf(MediaStorageException.class)
                .hasCauseInstanceOf(IOException.class);
    }

    @Test
    void storeWrapsSdkRuntimeFailureAsMediaStorageException() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.upload(any(), any(Map.class))).thenThrow(new RuntimeException("Invalid Signature"));

        assertThatThrownBy(() -> adapter().store("artworks/abc", "a.png", "image/png", new byte[]{1}))
                .isInstanceOf(MediaStorageException.class)
                .hasCauseInstanceOf(RuntimeException.class);
    }

    @Test
    void storeRejectsResponseWithoutPublicId() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.upload(any(), any(Map.class))).thenReturn(Map.of());

        assertThatThrownBy(() -> adapter().store("artworks/abc", "a.png", "image/png", new byte[]{1}))
                .isInstanceOf(MediaStorageException.class);
    }

    @Test
    void storeRejectsUnsafeFolder() {
        assertThatThrownBy(() -> adapter().store("../evil", "a.png", "image/png", new byte[]{1}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deleteDestroysAuthenticatedImageAndInvalidatesCache() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);

        adapter().delete("artcenter-test/artworks/abc/x");

        verify(uploader).destroy(eq("artcenter-test/artworks/abc/x"), optionsCaptor.capture());
        Map options = optionsCaptor.getValue();
        assertThat(options.get("type")).isEqualTo("authenticated");
        assertThat(options.get("resource_type")).isEqualTo("image");
        assertThat(options.get("invalidate")).isEqualTo(true);
    }

    @Test
    void deleteSwallowsProviderFailures() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.destroy(anyString(), any(Map.class))).thenThrow(new IOException("boom"));

        assertThatCode(() -> adapter().delete("artcenter-test/artworks/abc/x"))
                .doesNotThrowAnyException();
    }

    @Test
    void loadFetchesBytesFromSignedUrl() {
        CloudinaryMediaStorageAdapter spyAdapter = spy(adapter());
        doReturn("https://signed.example/img").when(spyAdapter).signedUrl("artcenter-test/artworks/abc/x");
        doReturn(new byte[]{9, 8, 7}).when(spyAdapter).fetch("https://signed.example/img");

        assertThat(spyAdapter.load("artcenter-test/artworks/abc/x")).containsExactly(9, 8, 7);
    }

    @Test
    void constructorFailsFastWhenCredentialsAreMissing() {
        assertThatThrownBy(() -> new CloudinaryMediaStorageAdapter("cloud", "key", "", "prefix"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CLOUDINARY_API_SECRET");
    }
}