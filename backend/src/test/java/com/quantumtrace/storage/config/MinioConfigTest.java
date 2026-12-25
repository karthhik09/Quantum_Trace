package com.quantumtrace.storage.config;

import io.minio.MinioClient;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MinioConfigTest {

    @Test
    void createsMinioClientBeanFromProperties() {
        MinioConfig config = new MinioConfig();
        MinioProperties properties = new MinioProperties(
                "http://localhost:9000", "test-access", "test-secret", "quantumtrace-evidence", false, false
        );

        MinioClient client = config.minioClient(properties);

        assertThat(client).isNotNull();
    }
}
