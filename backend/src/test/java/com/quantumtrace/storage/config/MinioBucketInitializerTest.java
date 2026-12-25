package com.quantumtrace.storage.config;

import com.quantumtrace.common.exception.StorageException;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MinioBucketInitializerTest {

    private final MinioProperties properties = new MinioProperties(
            "http://localhost:9000", "test-access", "test-secret", "quantumtrace-evidence", false, true
    );

    @Test
    void createsBucketWhenMissing() throws Exception {
        MinioClient client = mock(MinioClient.class);
        when(client.bucketExists(any(BucketExistsArgs.class))).thenReturn(false);

        MinioBucketInitializer initializer = new MinioBucketInitializer(client, properties);
        initializer.run(new DefaultApplicationArguments());

        verify(client).makeBucket(any(MakeBucketArgs.class));
    }

    @Test
    void skipsCreationWhenBucketAlreadyExists() throws Exception {
        MinioClient client = mock(MinioClient.class);
        when(client.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);

        MinioBucketInitializer initializer = new MinioBucketInitializer(client, properties);
        initializer.run(new DefaultApplicationArguments());

        verify(client, never()).makeBucket(any(MakeBucketArgs.class));
    }

    @Test
    void wrapsClientErrorsInStorageException() throws Exception {
        MinioClient client = mock(MinioClient.class);
        when(client.bucketExists(any(BucketExistsArgs.class))).thenThrow(new RuntimeException("connection refused"));

        MinioBucketInitializer initializer = new MinioBucketInitializer(client, properties);

        assertThatThrownBy(() -> initializer.run(new DefaultApplicationArguments()))
                .isInstanceOf(StorageException.class)
                .hasMessageContaining("quantumtrace-evidence");
    }
}
