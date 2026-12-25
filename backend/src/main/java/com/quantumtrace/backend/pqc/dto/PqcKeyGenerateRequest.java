package com.quantumtrace.backend.pqc.dto;

public record PqcKeyGenerateRequest(
        String keyId,
        String organisationId,
        String algorithm
) {
}

