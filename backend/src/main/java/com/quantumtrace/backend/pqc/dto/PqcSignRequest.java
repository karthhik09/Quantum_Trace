package com.quantumtrace.backend.pqc.dto;

public record PqcSignRequest(
        String keyId,
        String algorithm,
        String domainSeparator,
        String canonicalPayload
) {
}

