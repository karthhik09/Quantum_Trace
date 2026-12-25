package com.quantumtrace.evidence.api.dto;

import com.quantumtrace.evidence.domain.StorageStatus;

import java.time.Instant;

public record EvidenceUploadResponse(
        String evidenceId,
        String batchId,
        String eventId,
        String organisationId,
        String evidenceType,
        String canonicalizationSpec,
        String hashAlgorithm,
        String sha256Hash,
        long payloadSizeBytes,
        String objectBucket,
        String objectKey,
        StorageStatus storageStatus,
        boolean idempotentReplay,
        Instant createdAt
) {
}
