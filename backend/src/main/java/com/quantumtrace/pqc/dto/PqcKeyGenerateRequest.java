package com.quantumtrace.pqc.dto;

public record PqcKeyGenerateRequest(
        String keyId,
        String organisationId,
        String algorithm
) {
}

