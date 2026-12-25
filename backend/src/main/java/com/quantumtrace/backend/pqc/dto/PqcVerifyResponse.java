package com.quantumtrace.backend.pqc.dto;

public record PqcVerifyResponse(
        boolean valid,
        String keyId,
        String algorithm,
        String status
) {
}

