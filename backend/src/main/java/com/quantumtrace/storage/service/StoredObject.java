package com.quantumtrace.storage.service;

public record StoredObject(
        String bucket,
        String objectKey,
        long sizeBytes,
        String etag,
        String contentType
) {
}
