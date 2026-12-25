package com.quantumtrace.backend.verification.dto;

import java.time.Instant;

public record VerificationResult(
        String eventId,
        boolean signatureValid,
        boolean merkleProofValid,
        boolean ledgerRootMatch,
        String signingAlgorithm,
        String keyId,
        String status,
        Instant verifiedAt
) {
}

