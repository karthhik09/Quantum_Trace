package com.quantumtrace.evidence.api.dto;

import com.quantumtrace.evidence.domain.EvidenceEnvelope;
import com.quantumtrace.evidence.domain.StorageStatus;

import java.time.Instant;

public record EvidenceDetailResponse(
        String evidenceId,
        String batchId,
        String eventId,
        String organisationId,
        String evidenceType,
        Instant eventTimestamp,
        Instant createdAt,
        String canonicalizationSpec,
        String hashAlgorithm,
        String sha256Hash,
        long payloadSizeBytes,
        String objectBucket,
        String objectKey,
        StorageStatus storageStatus,
        boolean integrityCheckPassed,
        EvidenceEnvelope envelope
) {
}
