package com.quantumtrace.storage.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MinioPropertiesTest {

    @Test
    void normalizedEndpointPreservesExplicitHttpScheme() {
        MinioProperties props = new MinioProperties(
                "http://localhost:9000", "key", "secret", "bucket", false, true
        );
        assertThat(props.normalizedEndpoint()).isEqualTo("http://localhost:9000");
    }

    @Test
    void normalizedEndpointPreservesExplicitHttpsScheme() {
        MinioProperties props = new MinioProperties(
                "https://minio.example.com", "key", "secret", "bucket", false, true
        );
        assertThat(props.normalizedEndpoint()).isEqualTo("https://minio.example.com");
    }

    @Test
    void normalizedEndpointPrependsSchemeWhenMissing() {
        MinioProperties insecureProps = new MinioProperties(
                "localhost:9000", "key", "secret", "bucket", false, true
        );
        MinioProperties secureProps = new MinioProperties(
                "minio.example.com:9000", "key", "secret", "bucket", true, true
        );

        assertThat(insecureProps.normalizedEndpoint()).isEqualTo("http://localhost:9000");
        assertThat(secureProps.normalizedEndpoint()).isEqualTo("https://minio.example.com:9000");
    }
}
