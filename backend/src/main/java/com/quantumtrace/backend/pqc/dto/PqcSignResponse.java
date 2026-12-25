package com.quantumtrace.backend.pqc.dto;

public record PqcSignResponse(
        String keyId,
        String algorithm,
        String signatureBase64,
        int schemaVersion
) {
}

