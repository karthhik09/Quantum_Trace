package com.quantumtrace.pqc.dto;

public record PqcVerifyRequest(
        String keyId,
        String algorithm,
        String domainSeparator,
        String canonicalPayload,
        String signatureBase64
) {
}

