package com.quantumtrace.storage.service;

import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.common.exception.StorageException;
import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.MinioClient;
import io.minio.ObjectWriteResponse;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import io.minio.errors.ErrorResponseException;
import io.minio.messages.ErrorResponse;
import okhttp3.Headers;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MinioObjectStorageServiceTest {

    private final MinioClient minioClient = mock(MinioClient.class);
    private final MinioObjectStorageService storageService = new MinioObjectStorageService(minioClient);

    @Test
    void uploadStoresBytesAndReturnsMetadata() throws Exception {
        byte[] content = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);
        ObjectWriteResponse writeResponse = mock(ObjectWriteResponse.class);
        when(writeResponse.etag()).thenReturn("etag-123");
        when(minioClient.putObject(any(PutObjectArgs.class))).thenReturn(writeResponse);

        StoredObject result = storageService.upload("quantumtrace-evidence", "evidence/org/batch/id/envelope.json", content, "application/json");

        assertThat(result.bucket()).isEqualTo("quantumtrace-evidence");
        assertThat(result.objectKey()).isEqualTo("evidence/org/batch/id/envelope.json");
        assertThat(result.sizeBytes()).isEqualTo(content.length);
        assertThat(result.etag()).isEqualTo("etag-123");
        assertThat(result.contentType()).isEqualTo("application/json");
    }

    @Test
    void uploadRejectsNullContentOrBlankKey() {
        assertThatThrownBy(() -> storageService.upload("bucket", "key", null, "application/json"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storageService.upload("bucket", " ", new byte[0], "application/json"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storageService.upload("", "key", new byte[0], "application/json"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void downloadReturnsStoredBytes() throws Exception {
        byte[] expected = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
        GetObjectResponse response = new GetObjectResponse(
                Headers.of(), "bucket", null, "key", new ByteArrayInputStream(expected)
        );
        when(minioClient.getObject(any(GetObjectArgs.class))).thenReturn(response);

        byte[] actual = storageService.download("bucket", "key");

        assertThat(actual).isEqualTo(expected);
    }

    @Test
    void downloadThrowsResourceNotFoundWhenKeyMissing() throws Exception {
        ErrorResponseException notFound = mockErrorResponse("NoSuchKey");
        when(minioClient.getObject(any(GetObjectArgs.class))).thenThrow(notFound);

        assertThatThrownBy(() -> storageService.download("bucket", "missing.json"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("missing.json");
    }

    @Test
    void downloadWrapsUnexpectedErrorsInStorageException() throws Exception {
        when(minioClient.getObject(any(GetObjectArgs.class))).thenThrow(new RuntimeException("network down"));

        assertThatThrownBy(() -> storageService.download("bucket", "key"))
                .isInstanceOf(StorageException.class);
    }

    @Test
    void existsReturnsTrueWhenObjectPresent() throws Exception {
        when(minioClient.statObject(any(StatObjectArgs.class))).thenReturn(mock(StatObjectResponse.class));

        assertThat(storageService.exists("bucket", "key")).isTrue();
    }

    @Test
    void existsReturnsFalseWhenObjectMissing() throws Exception {
        ErrorResponseException notFound = mockErrorResponse("NoSuchKey");
        when(minioClient.statObject(any(StatObjectArgs.class))).thenThrow(notFound);

        assertThat(storageService.exists("bucket", "missing.json")).isFalse();
    }

    @Test
    void deleteRemovesObjectAndIgnoresMissingObject() throws Exception {
        storageService.delete("bucket", "key");
        verify(minioClient).removeObject(any(RemoveObjectArgs.class));

        ErrorResponseException notFound = mockErrorResponse("NoSuchKey");
        doThrow(notFound).when(minioClient).removeObject(any(RemoveObjectArgs.class));
        storageService.delete("bucket", "missing.json");
    }

    private ErrorResponseException mockErrorResponse(String code) {
        ErrorResponse errorResponse = mock(ErrorResponse.class);
        when(errorResponse.code()).thenReturn(code);
        ErrorResponseException ex = mock(ErrorResponseException.class);
        when(ex.errorResponse()).thenReturn(errorResponse);
        return ex;
    }
}
