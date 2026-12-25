package com.quantumtrace.backend.organisation.dto;

import com.quantumtrace.backend.organisation.entity.PqcKey;
import com.quantumtrace.backend.organisation.entity.PqcKeyStatus;

import java.time.Instant;

public record PqcKeyResponse(
        String keyId,
        String organisationId,
        String algorithm,
        String publicKeyReference,
        String publicKeyHash,
        Integer keyVersion,
        PqcKeyStatus status,
        Instant createdAt,
        Instant revokedAt
) {
    public static PqcKeyResponse from(PqcKey key) {
        return new PqcKeyResponse(
                key.getKeyId(),
                key.getOrganisationId(),
                key.getAlgorithm(),
                key.getPublicKeyReference(),
                key.getPublicKeyHash(),
                key.getKeyVersion(),
                key.getStatus(),
                key.getCreatedAt(),
                key.getRevokedAt()
        );
    }
}

