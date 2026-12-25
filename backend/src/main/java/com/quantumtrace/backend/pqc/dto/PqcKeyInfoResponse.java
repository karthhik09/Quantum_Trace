package com.quantumtrace.backend.pqc.dto;

public record PqcKeyInfoResponse(
        String keyId,
        String organisationId,
        String algorithm,
        String publicKeyBase64,
        String publicKeyHash,
        int publicKeyBytes,
        String status,
        String createdAt,
        String revokedAt
) {
}

