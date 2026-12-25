package com.quantumtrace.evidence.service;

import com.quantumtrace.evidence.api.dto.EvidenceUploadResponse;

public record EvidenceStoreResult(
        EvidenceUploadResponse response,
        boolean duplicate
) {
}
