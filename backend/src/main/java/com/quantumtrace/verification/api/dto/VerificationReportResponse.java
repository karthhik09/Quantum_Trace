package com.quantumtrace.verification.api.dto;

import java.time.Instant;
import java.util.Map;

public record VerificationReportResponse(
        String evidenceId,
        OverallVerificationStatus overallStatus,
        String storedSha256Hash,
        String calculatedSha256Hash,
        String merkleRoot,
        String blockchainTxId,
        Map<String, VerificationStageResult> stages,
        Instant verifiedAt
) {
}
