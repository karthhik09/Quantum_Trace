package com.quantumtrace.verification.api.dto;

public record VerificationStageResult(
        VerificationStageStatus status,
        String detail
) {
}
