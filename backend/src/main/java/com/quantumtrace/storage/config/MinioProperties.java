package com.quantumtrace.storage.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "quantumtrace.minio")
public record MinioProperties(
        @NotBlank(message = "MinIO endpoint must not be blank")
        String endpoint,

        @NotBlank(message = "MinIO access key must not be blank")
        String accessKey,

        @NotBlank(message = "MinIO secret key must not be blank")
        String secretKey,

        @NotBlank(message = "MinIO bucket name must not be blank")
        String bucket,

        boolean secure,

        boolean autoCreateBucket
) {
    public String normalizedEndpoint() {
        String trimmed = endpoint.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        return (secure ? "https://" : "http://") + trimmed;
    }
}
