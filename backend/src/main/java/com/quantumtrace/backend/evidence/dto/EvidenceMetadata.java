package com.quantumtrace.backend.evidence.dto;

public record EvidenceMetadata(
        String evidenceId,
        String contentHashSha256,
        String storageReference,
        long sizeBytes
) {
}

