package com.quantumtrace.backend.evidence.dto;

// Agreed off-chain evidence storage request (Developer 2 boundary).
public record EvidenceStoreRequest(
        String eventId,
        String batchId,
        String eventType,
        String signerOrgId,
        String keyId,
        String algorithm,
        String canonicalPayload,
        String signatureBase64,
        int schemaVersion
) {
}

