package com.quantumtrace.pqc.dto;

public record PqcSignResponse(
        String keyId,
        String algorithm,
        String signatureBase64,
        int schemaVersion
) {
}

